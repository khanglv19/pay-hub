"use client";

import { useRouter } from "next/navigation";
import { useState, useTransition } from "react";

import { AmountField } from "@/components/amount-field";
import { ConfirmWithPin } from "@/components/confirm-with-pin";
import { Button, ErrorText } from "@/components/ui";
import { newIdempotencyKey, payQr } from "@/lib/actions";
import { formatMoney } from "@/lib/format";
import type { QrCode } from "@/lib/types";

export function PayForm({ qr, balance, idempotencyKey }: { qr: QrCode; balance: number; idempotencyKey: string }) {
  const router = useRouter();
  const [amount, setAmount] = useState(qr.amount ?? 0);
  const [key, setKey] = useState(idempotencyKey);
  const [confirming, setConfirming] = useState(qr.amount !== null);
  const [error, setError] = useState<string>();
  const [pending, startTransition] = useTransition();

  if (!confirming) {
    return (
      <>
        <p className="text-muted">Trả tiền cho</p>
        <h1 className="text-2xl font-semibold">{qr.shopName}</h1>
        <form
          className="mt-6 space-y-5"
          onSubmit={(event) => {
            event.preventDefault();
            if (amount < 1_000) setError("Số tiền tối thiểu là 1.000đ.");
            else if (amount > balance) setError(`Ví của bạn chỉ còn ${formatMoney(balance)}.`);
            else {
              setError(undefined);
              setConfirming(true);
            }
          }}
        >
          <AmountField value={amount} onChange={setAmount} hint={`Số dư: ${formatMoney(balance)}`} />
          <ErrorText>{error}</ErrorText>
          <Button disabled={pending}>Tiếp tục</Button>
        </form>
      </>
    );
  }

  return (
    <>
      <h1 className="text-2xl font-semibold">Xác nhận trả tiền</h1>
      <dl className="my-6 rounded-2xl bg-white p-5">
        <dt className="text-muted">Số tiền</dt>
        <dd className="text-3xl font-bold tracking-tight tabular-nums">{formatMoney(amount)}</dd>
        <dt className="mt-4 text-muted">Cửa hàng</dt>
        <dd className="text-lg font-semibold">{qr.shopName}</dd>
        {qr.description && (
          <>
            <dt className="mt-4 text-muted">Nội dung</dt>
            <dd className="break-words">{qr.description}</dd>
          </>
        )}
      </dl>
      <ConfirmWithPin
        label="Nhập mã PIN để trả"
        busyText="Đang trả tiền…"
        backLabel={qr.amount === null ? "Sửa số tiền" : "Không trả nữa"}
        stepUp={{ type: "QR_PAYMENT", target: qr.code, amount }}
        submit={(pin, stepUpId) => payQr({ code: qr.code, amount, pin, idempotencyKey: key, stepUpId })}
        onBack={() => {
          if (qr.amount !== null) {
            router.push("/");
            return;
          }
          // Số tiền có thể đổi nên đây là một yêu cầu mới.
          startTransition(async () => {
            setKey(await newIdempotencyKey());
            setConfirming(false);
          });
        }}
      />
    </>
  );
}
