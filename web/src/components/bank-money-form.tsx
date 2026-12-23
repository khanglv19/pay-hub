"use client";

import { useState, useTransition } from "react";

import { moveBankMoney, newIdempotencyKey } from "@/lib/actions";
import { formatMoney } from "@/lib/format";
import type { LinkedAccount } from "@/lib/types";

import { AmountField } from "./amount-field";
import { ConfirmWithPin } from "./confirm-with-pin";
import { Button, ErrorText } from "./ui";

const TEXT = {
  topups: { title: "Nạp tiền", confirm: "Xác nhận nạp tiền", pin: "Nhập mã PIN để nạp", from: "Từ" },
  withdrawals: { title: "Rút tiền", confirm: "Xác nhận rút tiền", pin: "Nhập mã PIN để rút", from: "Về" },
};
const MIN = 10_000;
const MAX = 50_000_000;

export function BankMoneyForm({
  kind,
  balance,
  account,
  fixedFee,
  rateBps,
}: {
  kind: keyof typeof TEXT;
  balance: number;
  account: LinkedAccount;
  fixedFee: number;
  rateBps: number;
}) {
  const [amount, setAmount] = useState(0);
  const [idempotencyKey, setIdempotencyKey] = useState<string>();
  const [error, setError] = useState<string>();
  const [pending, startTransition] = useTransition();
  const text = TEXT[kind];
  const fee = fixedFee + Math.floor((amount * rateBps) / 10_000);

  const toConfirm = () => {
    if (amount < MIN || amount > MAX) {
      setError(`Mỗi lần từ ${formatMoney(MIN)} đến ${formatMoney(MAX)}.`);
    } else if (kind === "withdrawals" && amount + fee > balance) {
      setError(`Cần ${formatMoney(amount + fee)} gồm cả phí, ví chỉ còn ${formatMoney(balance)}.`);
    } else {
      setError(undefined);
      startTransition(async () => setIdempotencyKey(await newIdempotencyKey()));
    }
  };

  if (idempotencyKey) {
    return (
      <>
        <h1 className="text-2xl font-semibold">{text.confirm}</h1>
        <dl className="my-6 rounded-2xl bg-white p-5">
          <dt className="text-muted">Số tiền</dt>
          <dd className="text-3xl font-bold tracking-tight tabular-nums">{formatMoney(amount)}</dd>
          <dt className="mt-4 text-muted">{text.from}</dt>
          <dd className="text-lg font-semibold">{account.bankName}</dd>
          <dd className="tabular-nums">{account.accountMasked}</dd>
          {fee > 0 && (
            <>
              <dt className="mt-4 text-muted">Phí</dt>
              <dd className="tabular-nums">
                {formatMoney(fee)}, tổng trừ từ ví {formatMoney(amount + fee)}
              </dd>
            </>
          )}
        </dl>
        <ConfirmWithPin
          label={text.pin}
          busyText="Đang gửi yêu cầu…"
          backLabel="Sửa số tiền"
          stepUp={kind === "withdrawals" ? { type: "WITHDRAWAL", target: "", amount } : undefined}
          submit={(pin, stepUpId) => moveBankMoney({ kind, amount, pin, idempotencyKey, stepUpId })}
          onBack={() => setIdempotencyKey(undefined)}
        />
      </>
    );
  }

  return (
    <>
      <h1 className="text-2xl font-semibold">{text.title}</h1>
      <p className="mt-2 text-muted">
        {text.from} {account.bankName}, {account.accountMasked}
      </p>
      <form
        className="mt-6 space-y-5"
        onSubmit={(event) => {
          event.preventDefault();
          toConfirm();
        }}
      >
        <AmountField value={amount} onChange={setAmount} hint={`Số dư ví: ${formatMoney(balance)}`} />
        <ErrorText>{error}</ErrorText>
        <Button disabled={pending}>Tiếp tục</Button>
      </form>
    </>
  );
}
