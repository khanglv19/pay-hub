"use client";

import { useState, useTransition } from "react";

import { AmountField } from "@/components/amount-field";
import { ConfirmWithPin } from "@/components/confirm-with-pin";
import { Button, ErrorText, Field } from "@/components/ui";
import { prepareTransfer, transfer } from "@/lib/actions";
import { formatMoney } from "@/lib/format";

type Recipient = { phone: string; maskedName: string; idempotencyKey: string };

export function TransferForm({ balance, fixedFee, rateBps }: { balance: number; fixedFee: number; rateBps: number }) {
  const [phone, setPhone] = useState("");
  const [amount, setAmount] = useState(0);
  const [note, setNote] = useState("");
  const [recipient, setRecipient] = useState<Recipient>();
  const [error, setError] = useState<string>();
  const [pending, startTransition] = useTransition();

  const fee = fixedFee + Math.floor((amount * rateBps) / 10_000);

  const toConfirm = () => {
    if (amount < 1_000) {
      setError("Số tiền chuyển tối thiểu là 1.000đ.");
      return;
    }
    if (amount + fee > balance) {
      setError(
        fee > 0
          ? `Cần ${formatMoney(amount + fee)} gồm cả phí, ví chỉ còn ${formatMoney(balance)}.`
          : `Ví của bạn chỉ còn ${formatMoney(balance)}.`,
      );
      return;
    }
    startTransition(async () => {
      const draft = await prepareTransfer(phone);
      setError(draft.ok ? undefined : draft.message);
      if (draft.ok) setRecipient(draft);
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
          {fee > 0 && (
            <>
              <dt className="mt-4 text-muted">Phí</dt>
              <dd className="tabular-nums">
                {formatMoney(fee)}, tổng trừ từ ví {formatMoney(amount + fee)}
              </dd>
            </>
          )}
          {note && (
            <>
              <dt className="mt-4 text-muted">Lời nhắn</dt>
              <dd className="break-words">{note}</dd>
            </>
          )}
        </dl>
        <ConfirmWithPin
          label="Nhập mã PIN để chuyển"
          busyText="Đang chuyển tiền…"
          backLabel="Sửa thông tin"
          stepUp={{ type: "TRANSFER", target: recipient.phone, amount }}
          submit={(pin, stepUpId) =>
            transfer({
              receiverPhone: recipient.phone,
              amount,
              note,
              pin,
              idempotencyKey: recipient.idempotencyKey,
              stepUpId,
            })
          }
          onBack={() => setRecipient(undefined)}
        />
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
