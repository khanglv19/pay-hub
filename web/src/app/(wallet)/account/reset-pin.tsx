"use client";

import { useState, useTransition } from "react";

import { NewPin } from "@/components/new-pin";
import { PinInput } from "@/components/pin-input";
import { ErrorText, TextButton } from "@/components/ui";
import { requestPinReset, resetPin } from "@/lib/actions";

type Step = "idle" | "code" | "pin" | "done";

export function ResetPin() {
  const [step, setStep] = useState<Step>("idle");
  const [code, setCode] = useState("");
  const [error, setError] = useState<string>();
  const [pending, startTransition] = useTransition();

  const start = () =>
    startTransition(async () => {
      const result = await requestPinReset();
      setError(result?.error);
      if (!result?.error) setStep("code");
    });

  const save = async (pin: string) => {
    const result = await resetPin(code, pin);
    if (!result?.error) {
      setStep("done");
      return undefined;
    }
    // PIN yếu thì chọn lại PIN, còn mã sai thì phải nhập lại mã; quay về bước mã luôn đúng cho cả hai.
    setCode("");
    setError(result.error);
    setStep("code");
    return result;
  };

  if (step === "pin") return <NewPin save={save} />;
  return (
    <div className="space-y-3">
      {step === "done" && <p role="status">Đã đổi mã PIN.</p>}
      {step === "code" ? (
        <PinInput
          label="Mã vừa gửi tới email của bạn"
          masked={false}
          value={code}
          onChange={setCode}
          onComplete={() => {
            setError(undefined);
            setStep("pin");
          }}
          autoFocus
        />
      ) : (
        <TextButton onClick={start} disabled={pending}>
          Đặt lại mã PIN
        </TextButton>
      )}
      <ErrorText>{error}</ErrorText>
    </div>
  );
}
