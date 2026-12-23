"use client";

import { useState, useTransition } from "react";

import { PinInput } from "@/components/pin-input";
import { ErrorText, TextButton } from "@/components/ui";
import { resendOtp, verifyEmail } from "@/lib/actions";

export function VerifyForm({ phone }: { phone: string }) {
  const [code, setCode] = useState("");
  const [error, setError] = useState<string>();
  const [notice, setNotice] = useState<string>();
  const [pending, startTransition] = useTransition();

  const submit = (value: string) =>
    startTransition(async () => {
      setNotice(undefined);
      const result = await verifyEmail(phone, value);
      setError(result?.error);
      setCode("");
    });

  const resend = () =>
    startTransition(async () => {
      const result = await resendOtp(phone);
      setError(result?.error);
      setNotice(result?.error ? undefined : "Đã gửi mã mới.");
    });

  return (
    <div className="mt-6 space-y-4">
      <PinInput label="Mã xác minh" masked={false} value={code} onChange={setCode} onComplete={submit} busy={pending} autoFocus />
      <ErrorText>{error}</ErrorText>
      {notice && <p role="status">{notice}</p>}
      <TextButton onClick={resend} disabled={pending}>
        Gửi lại mã
      </TextButton>
    </div>
  );
}
