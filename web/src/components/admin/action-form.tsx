"use client";

import { useActionState, type ReactNode } from "react";

import { ErrorText } from "@/components/ui";
import type { FormState } from "@/lib/types";

export const smallButton =
  "inline-flex min-h-10 items-center justify-center rounded-lg px-4 text-sm font-semibold disabled:opacity-55";
const TONE = {
  primary: "bg-note text-white hover:bg-note-deep",
  plain: "border border-line bg-white hover:border-muted",
  danger: "border border-danger bg-white text-danger hover:bg-danger hover:text-white",
};

/** Form của khu vận hành: các ô nhập, một hay nhiều nút gửi, lỗi hiện ngay dưới. */
export function ActionForm({
  action,
  children,
  buttons,
  doneText,
  className = "",
}: {
  action: (state: FormState, form: FormData) => Promise<FormState>;
  children?: ReactNode;
  /** Có `name` và `value` khi một form có nhiều lựa chọn. */
  buttons: { label: string; tone?: keyof typeof TONE; name?: string; value?: string }[];
  doneText?: string;
  className?: string;
}) {
  const [state, formAction, pending] = useActionState(action, undefined);
  return (
    <form action={formAction} className={className}>
      {children}
      <div className="flex flex-wrap items-center gap-2">
        {buttons.map(({ label, tone = "primary", ...button }) => (
          <button key={label} disabled={pending} className={`${smallButton} ${TONE[tone]}`} {...button}>
            {label}
          </button>
        ))}
        {pending && (
          <span role="status" className="text-sm text-muted">
            Đang gửi…
          </span>
        )}
        {!pending && state?.done && doneText && (
          <span role="status" className="text-sm font-medium text-in">
            {doneText}
          </span>
        )}
      </div>
      <ErrorText>{pending ? undefined : state?.error}</ErrorText>
    </form>
  );
}
