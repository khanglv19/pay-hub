"use client";

import Link from "next/link";
import { useState, useTransition } from "react";

import type { ActionFailure, StepUpAction } from "@/lib/types";

import { PinInput } from "./pin-input";
import { StepUpPanel } from "./step-up-panel";
import { ErrorText, TextButton } from "./ui";

/** Bước cuối của mọi giao dịch: nhập PIN, và xác thực thêm nếu PayHub yêu cầu. */
export function ConfirmWithPin({
  label,
  busyText,
  backLabel,
  stepUp,
  submit,
  onBack,
}: {
  label: string;
  busyText: string;
  backLabel: string;
  /** Bỏ trống nếu loại giao dịch này không bao giờ cần xác thực thêm. */
  stepUp?: StepUpAction;
  /** Chỉ trả về khi thất bại; thành công thì đã chuyển sang trang khác. */
  submit: (pin: string, stepUpId?: string) => Promise<ActionFailure>;
  onBack: () => void;
}) {
  const [pin, setPin] = useState("");
  const [error, setError] = useState<ActionFailure>();
  const [pending, startTransition] = useTransition();

  const send = (value: string, stepUpId?: string) =>
    startTransition(async () => {
      const failure = await submit(value, stepUpId);
      setError(failure);
      // Giữ PIN khi cần xác thực thêm, để xong là gửi lại ngay.
      if (failure?.code !== "STEP_UP_REQUIRED") setPin("");
    });

  if (stepUp && error?.code === "STEP_UP_REQUIRED") {
    return pending ? (
      <p role="status" className="mt-6">
        {busyText}
      </p>
    ) : (
      <StepUpPanel action={stepUp} onVerified={(id) => send(pin, id)} onCancel={onBack} />
    );
  }
  return (
    <>
      <PinInput label={label} value={pin} onChange={setPin} onComplete={(value) => send(value)} busy={pending} autoFocus />
      <div className="mt-4 space-y-3">
        {pending && <p role="status">{busyText}</p>}
        <ErrorText>{pending ? undefined : error?.message}</ErrorText>
        {error?.code === "PIN_LOCKED" && (
          <Link href="/account" className="block font-medium text-note underline underline-offset-4">
            Đặt lại mã PIN
          </Link>
        )}
        <TextButton disabled={pending} onClick={onBack}>
          {backLabel}
        </TextButton>
      </div>
    </>
  );
}
