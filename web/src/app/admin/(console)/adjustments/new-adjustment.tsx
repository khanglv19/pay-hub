"use client";

import { useState } from "react";

import { ActionForm } from "@/components/admin/action-form";
import { Field, Select } from "@/components/ui";
import { createAdjustment } from "@/lib/admin-actions";
import { formatNumber } from "@/lib/format";

/** Giữ giá trị trong state để khi báo lỗi thì không phải nhập lại từ đầu. */
export function NewAdjustment({
  mismatchId,
  amount,
  direction,
}: {
  mismatchId?: string;
  amount: number;
  direction: "CREDIT" | "DEBIT";
}) {
  const [form, setForm] = useState({
    phone: "",
    direction: direction as string,
    amount,
    counterpart: mismatchId ? "BANK_ESCROW" : "FEE_REVENUE",
    reason: "",
  });
  const change = (patch: Partial<typeof form>) => setForm({ ...form, ...patch });
  return (
    <ActionForm
      action={createAdjustment}
      buttons={[{ label: "Lập phiếu" }]}
      doneText="Đã lập phiếu, chờ kế toán khác duyệt."
      className="mt-4 grid gap-4 sm:grid-cols-2"
    >
      <Field label="Số điện thoại khách" name="phone" type="tel" required value={form.phone} onChange={(event) => change({ phone: event.target.value })} />
      <Field
        label="Số tiền"
        name="amount"
        inputMode="numeric"
        required
        value={form.amount ? formatNumber(form.amount) : ""}
        onChange={(event) => change({ amount: Number(event.target.value.replace(/\D/g, "").slice(0, 12)) })}
      />
      <Select label="Chiều" name="direction" value={form.direction} onChange={(event) => change({ direction: event.target.value })}>
        <option value="CREDIT">Cộng vào ví khách</option>
        <option value="DEBIT">Trừ khỏi ví khách</option>
      </Select>
      <Select label="Đối ứng với" name="counterpart" value={form.counterpart} onChange={(event) => change({ counterpart: event.target.value })}>
        <option value="FEE_REVENUE">Doanh thu phí: PayHub tự chịu hoặc tự thu</option>
        <option value="BANK_ESCROW">Tiền ở ngân hàng: ghi bù cho khớp sao kê</option>
      </Select>
      <div className="sm:col-span-2">
        <Field label="Lý do, khách cũng thấy" name="reason" required maxLength={200} value={form.reason} onChange={(event) => change({ reason: event.target.value })} />
      </div>
      {mismatchId && (
        <p className="text-sm text-muted sm:col-span-2">
          Khi phiếu được duyệt, sai lệch {mismatchId} sẽ tự chuyển sang đã xử lý.
          <input type="hidden" name="mismatchId" value={mismatchId} />
        </p>
      )}
    </ActionForm>
  );
}
