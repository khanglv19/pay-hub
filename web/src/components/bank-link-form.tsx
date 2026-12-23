"use client";

import { useState, useTransition } from "react";

import { confirmBankLink, requestBankLink } from "@/lib/actions";
import type { Bank } from "@/lib/types";

import { PinInput } from "./pin-input";
import { Button, ErrorText, Field, TextButton } from "./ui";

export function BankLinkForm({ banks }: { banks: Bank[] }) {
  const [bankCode, setBankCode] = useState("");
  const [accountNo, setAccountNo] = useState("");
  const [request, setRequest] = useState<{ requestId: string; accountMasked: string }>();
  const [otp, setOtp] = useState("");
  const [error, setError] = useState<string>();
  const [pending, startTransition] = useTransition();

  const start = () =>
    startTransition(async () => {
      const draft = await requestBankLink(bankCode, accountNo);
      setError(draft.ok ? undefined : draft.message);
      if (draft.ok) setRequest(draft);
    });

  const confirm = (code: string) => {
    if (!request) return;
    startTransition(async () => {
      const failure = await confirmBankLink(request.requestId, code);
      setOtp("");
      setError(failure.message);
    });
  };

  if (request) {
    return (
      <div className="space-y-4">
        <p>
          Ngân hàng vừa gửi mã tới số điện thoại đăng ký của tài khoản {request.accountMasked}. Với ngân hàng giả lập,
          tin nhắn nằm trong hộp thư thử.
        </p>
        <PinInput label="Mã từ ngân hàng" masked={false} value={otp} onChange={setOtp} onComplete={confirm} busy={pending} autoFocus />
        <ErrorText>{error}</ErrorText>
        <TextButton
          disabled={pending}
          onClick={() => {
            setRequest(undefined);
            setError(undefined);
          }}
        >
          Nhập lại số tài khoản
        </TextButton>
      </div>
    );
  }

  return (
    <form
      className="space-y-4"
      onSubmit={(event) => {
        event.preventDefault();
        start();
      }}
    >
      <fieldset>
        <legend className="mb-1.5 text-sm font-medium">Ngân hàng</legend>
        <div className="divide-y divide-line overflow-hidden rounded-xl border border-line bg-white">
          {banks.map((bank) => (
            <label key={bank.code} className="flex min-h-12 cursor-pointer items-center gap-3 px-4 has-checked:bg-note/8 has-checked:font-semibold">
              <input
                type="radio"
                name="bankCode"
                required
                value={bank.code}
                checked={bankCode === bank.code}
                onChange={() => setBankCode(bank.code)}
                className="size-4 accent-note"
              />
              {bank.name}
            </label>
          ))}
        </div>
      </fieldset>
      <Field
        label="Số tài khoản"
        name="accountNo"
        inputMode="numeric"
        autoComplete="off"
        required
        pattern="\d{6,19}"
        title="6 đến 19 chữ số"
        value={accountNo}
        onChange={(event) => setAccountNo(event.target.value.trim())}
      />
      <ErrorText>{error}</ErrorText>
      <Button disabled={pending}>{pending ? "Đang hỏi ngân hàng…" : "Liên kết"}</Button>
    </form>
  );
}
