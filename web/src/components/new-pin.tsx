"use client";

import { useState, useTransition } from "react";

import type { FormState } from "@/lib/types";

import { PinInput } from "./pin-input";
import { ErrorText } from "./ui";

/** Nhập PIN mới hai lần rồi mới gửi. */
export function NewPin({ save }: { save: (pin: string) => Promise<FormState> }) {
  const [first, setFirst] = useState("");
  const [second, setSecond] = useState("");
  const [error, setError] = useState<string>();
  const [pending, startTransition] = useTransition();

  const restart = (message?: string) => {
    setFirst("");
    setSecond("");
    setError(message);
  };

  const confirm = (value: string) => {
    if (value !== first) {
      restart("Hai lần nhập không giống nhau. Nhập lại từ đầu.");
      return;
    }
    startTransition(async () => {
      const result = await save(value);
      if (result?.error) restart(result.error);
    });
  };

  return (
    <div className="space-y-4">
      {first.length < 6 ? (
        <PinInput key="first" label="Mã PIN mới" value={first} onChange={setFirst} autoFocus />
      ) : (
        <PinInput key="second" label="Nhập lại mã PIN" value={second} onChange={setSecond} onComplete={confirm} busy={pending} autoFocus />
      )}
      <ErrorText>{error}</ErrorText>
    </div>
  );
}
