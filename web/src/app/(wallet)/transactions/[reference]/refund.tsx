"use client";

import { useState, useTransition } from "react";

import { ConfirmWithPin } from "@/components/confirm-with-pin";
import { TextButton } from "@/components/ui";
import { newIdempotencyKey, refund } from "@/lib/actions";
import { formatMoney } from "@/lib/format";

export function Refund({ reference, amount }: { reference: string; amount: number }) {
  const [idempotencyKey, setIdempotencyKey] = useState<string>();
  const [pending, startTransition] = useTransition();
  if (!idempotencyKey) {
    return (
      <TextButton disabled={pending} onClick={() => startTransition(async () => setIdempotencyKey(await newIdempotencyKey()))}>
        Hoàn tiền cho khách
      </TextButton>
    );
  }
  return (
    <section className="mt-4">
      <h2 className="text-lg font-semibold">Hoàn {formatMoney(amount)}</h2>
      <p className="mt-1 mb-4 text-muted">Khách nhận lại đủ số tiền, phí được trả lại cho bạn. Không hoàn một phần được.</p>
      <ConfirmWithPin
        label="Nhập mã PIN để hoàn tiền"
        busyText="Đang hoàn tiền…"
        backLabel="Không hoàn nữa"
        submit={(pin) => refund({ reference, pin, idempotencyKey })}
        onBack={() => setIdempotencyKey(undefined)}
      />
    </section>
  );
}
