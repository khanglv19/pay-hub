"use client";

import { ScanFace } from "lucide-react";
import { useState, useTransition } from "react";

import { requestStepUp, verifyStepUp } from "@/lib/actions";
import type { StepUpAction } from "@/lib/types";

import { PinInput } from "./pin-input";
import { Button, ErrorText, TextButton } from "./ui";

/** Xác thực thêm bằng OTP rồi khuôn mặt. Một lần xác thực chỉ dùng cho đúng giao dịch này. */
export function StepUpPanel({
  action,
  onVerified,
  onCancel,
}: {
  action: StepUpAction;
  onVerified: (id: string) => void;
  onCancel: () => void;
}) {
  const [id, setId] = useState<string>();
  const [otp, setOtp] = useState("");
  const [error, setError] = useState<string>();
  const [pending, startTransition] = useTransition();

  const sendCode = () =>
    startTransition(async () => {
      const result = await requestStepUp(action);
      setOtp("");
      setError(result.ok ? undefined : result.message);
      if (result.ok) setId(result.id);
    });

  const verify = (face: "OWNER" | "SOMEONE_ELSE") => {
    if (!id) return;
    startTransition(async () => {
      const failure = await verifyStepUp(id, otp, face);
      if (!failure) {
        onVerified(id);
        return;
      }
      setError(failure.message);
      if (failure.code !== "FACE_MISMATCH") setOtp("");
    });
  };

  return (
    <section className="mt-6 rounded-2xl border border-line bg-white p-5">
      <h2 className="text-lg font-semibold">Xác thực thêm</h2>
      <p className="mt-1 text-muted">
        Giao dịch lớn, nhiều lần liên tiếp hoặc từ thiết bị mới cần mã gửi qua email và khuôn mặt của chủ ví.
      </p>
      <div className="mt-5 space-y-4">
        {!id ? (
          <Button type="button" onClick={sendCode} disabled={pending}>
            {pending ? "Đang gửi mã…" : "Gửi mã tới email"}
          </Button>
        ) : (
          <>
            <PinInput label="Mã vừa gửi tới email của bạn" masked={false} value={otp} onChange={setOtp} busy={pending} autoFocus />
            {otp.length === 6 && (
              <div>
                <p className="text-sm text-muted">Khuôn mặt được mô phỏng: chọn người đang đứng trước máy.</p>
                <Button type="button" className="mt-2" onClick={() => verify("OWNER")} disabled={pending}>
                  <ScanFace aria-hidden className="size-5" />
                  Quét khuôn mặt của tôi
                </Button>
                <TextButton onClick={() => verify("SOMEONE_ELSE")} disabled={pending}>
                  Thử với khuôn mặt người khác
                </TextButton>
              </div>
            )}
          </>
        )}
        <ErrorText>{pending ? undefined : error}</ErrorText>
        <div className="flex gap-6">
          {id && (
            <TextButton onClick={sendCode} disabled={pending}>
              Gửi lại mã
            </TextButton>
          )}
          <TextButton onClick={onCancel} disabled={pending}>
            Hủy
          </TextButton>
        </div>
      </div>
    </section>
  );
}
