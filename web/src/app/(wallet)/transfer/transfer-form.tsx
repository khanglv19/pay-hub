"use client";

import Link from "next/link";
import { useState, useTransition } from "react";

import { AmountField } from "@/components/amount-field";
import { PinInput } from "@/components/pin-input";
import { Button, ErrorText, Field, TextButton } from "@/components/ui";
import { prepareTransfer, transfer } from "@/lib/actions";
import { formatMoney } from "@/lib/format";

type Recipient = { phone: string; maskedName: string; idempotencyKey: string };

export function TransferForm({ balance }: { balance: number }) {
  const [phone, setPhone] = useState("");
  const [amount, setAmount] = useState(0);
  const [note, setNote] = useState("");
  const [recipient, setRecipient] = useState<Recipient>();
  const [pin, setPin] = useState("");
  const [error, setError] = useState<string>();
  const [errorCode, setErrorCode] = useState<string>();
  const [pending, startTransition] = useTransition();

  const toConfirm = () => {
    if (amount < 1_000) {
      setError("Số tiền chuyển tối thiểu là 1.000đ.");
      return;
    }
    if (amount > balance) {
      setError(`Ví của bạn chỉ còn ${formatMoney(balance)}.`);
      return;
    }
    startTransition(async () => {
      const draft = await prepareTransfer(phone);
      setError(draft.ok ? undefined : draft.message);
      if (draft.ok) setRecipient(draft);
    });
  };

  const confirm = (value: string) => {
    if (!recipient) return;
    startTransition(async () => {
      const failure = await transfer({
        receiverPhone: recipient.phone,
        amount,
        note,
        pin: value,
        idempotencyKey: recipient.idempotencyKey,
      });
      setPin("");
      setError(failure.message);
      setErrorCode(failure.code);
    });
  };

  if (recipient) {
    return (
      <>
        <h1 className="text-2xl font-semibold">Xác nhận chuyển tiền</h1>
        <dl className="my-6 rounded-2xl bg-white p-5">
          <dt className="text-muted">Số tiền</dt>
          <dd className="text-3xl font-bold tracking-tight tabular-nums">{formatMoney(amount)}</dd>
          <dt className="mt-4 text-muted">Người nhận</dt>
          <dd className="text-lg font-semibold">{recipient.maskedName}</dd>
          <dd className="tabular-nums">{recipient.phone}</dd>
          {note && (
            <>
              <dt className="mt-4 text-muted">Lời nhắn</dt>
              <dd className="break-words">{note}</dd>
            </>
          )}
        </dl>
        <PinInput label="Nhập mã PIN để chuyển" value={pin} onChange={setPin} onComplete={confirm} busy={pending} autoFocus />
        <div className="mt-4 space-y-3">
          {pending && <p role="status">Đang chuyển tiền…</p>}
          <ErrorText>{pending ? undefined : error}</ErrorText>
          {errorCode === "PIN_LOCKED" && (
            <Link href="/account" className="block font-medium text-note underline underline-offset-4">
              Đặt lại mã PIN
            </Link>
          )}
          <TextButton
            disabled={pending}
            onClick={() => {
              setRecipient(undefined);
              setError(undefined);
              setErrorCode(undefined);
              setPin("");
            }}
          >
            Sửa thông tin
          </TextButton>
        </div>
      </>
    );
  }

  return (
    <>
      <h1 className="text-2xl font-semibold">Chuyển tiền</h1>
      <form
        className="mt-6 space-y-5"
        onSubmit={(event) => {
          event.preventDefault();
          toConfirm();
        }}
      >
        <Field
          label="Số điện thoại người nhận"
          name="receiverPhone"
          type="tel"
          autoComplete="off"
          required
          value={phone}
          onChange={(event) => setPhone(event.target.value)}
        />
        <AmountField value={amount} onChange={setAmount} hint={`Số dư: ${formatMoney(balance)}`} />
        <Field label="Lời nhắn (không bắt buộc)" name="note" maxLength={200} value={note} onChange={(event) => setNote(event.target.value)} />
        <ErrorText>{error}</ErrorText>
        <Button disabled={pending}>{pending ? "Đang tìm người nhận…" : "Tiếp tục"}</Button>
      </form>
    </>
  );
}
