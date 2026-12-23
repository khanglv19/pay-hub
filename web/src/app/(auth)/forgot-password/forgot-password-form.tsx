"use client";

import { useState, useTransition } from "react";

import { PinInput } from "@/components/pin-input";
import { Button, ErrorText, Field, TextButton } from "@/components/ui";
import { requestPasswordReset, resetPassword } from "@/lib/actions";

type Step = "phone" | "code" | "password";

export function ForgotPasswordForm() {
  const [step, setStep] = useState<Step>("phone");
  const [phone, setPhone] = useState("");
  const [code, setCode] = useState("");
  const [password, setPassword] = useState("");
  const [error, setError] = useState<string>();
  const [pending, startTransition] = useTransition();

  const sendCode = () =>
    startTransition(async () => {
      const result = await requestPasswordReset(phone);
      setError(result?.error);
      if (!result?.error) setStep("code");
    });

  const save = () =>
    startTransition(async () => {
      const failure = await resetPassword(phone, code, password);
      setError(failure.message);
      if (failure.code.startsWith("OTP_")) {
        setCode("");
        setStep("code");
      }
    });

  return (
    <form
      className="mt-4 space-y-4"
      onSubmit={(event) => {
        event.preventDefault();
        if (step === "phone") sendCode();
        if (step === "password") save();
      }}
    >
      {step === "phone" && (
        <>
          <p className="text-muted">Nhập số điện thoại của ví. PayHub gửi mã tới email bạn đã đăng ký.</p>
          <Field label="Số điện thoại" name="phone" type="tel" autoComplete="tel" required value={phone} onChange={(event) => setPhone(event.target.value)} />
        </>
      )}
      {step === "code" && (
        <>
          <p className="text-muted">Nếu số {phone} có ví, mã đã được gửi tới email của ví đó.</p>
          <PinInput
            label="Mã trong email"
            masked={false}
            value={code}
            onChange={setCode}
            onComplete={() => {
              setError(undefined);
              setStep("password");
            }}
            autoFocus
          />
        </>
      )}
      {step === "password" && (
        <Field
          label="Mật khẩu mới"
          name="newPassword"
          type="password"
          autoComplete="new-password"
          hint="Từ 8 ký tự, có cả chữ và số"
          required
          autoFocus
          value={password}
          onChange={(event) => setPassword(event.target.value)}
        />
      )}
      <ErrorText>{error}</ErrorText>
      {step === "phone" && <Button disabled={pending}>{pending ? "Đang gửi mã…" : "Gửi mã"}</Button>}
      {step === "code" && (
        <TextButton onClick={sendCode} disabled={pending}>
          Gửi lại mã
        </TextButton>
      )}
      {step === "password" && <Button disabled={pending}>{pending ? "Đang đổi…" : "Đổi mật khẩu"}</Button>}
    </form>
  );
}
