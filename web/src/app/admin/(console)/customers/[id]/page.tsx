import type { Metadata } from "next";

import { ActionForm } from "@/components/admin/action-form";
import { TransactionsTable } from "@/components/admin/transactions-table";
import { Field } from "@/components/ui";
import { setWalletLocked } from "@/lib/admin-actions";
import type { CustomerDetail } from "@/lib/admin-types";
import { staffLoad } from "@/lib/api";
import { formatMoney } from "@/lib/format";

export const metadata: Metadata = { title: "Khách hàng" };

export default async function CustomerPage({ params }: { params: Promise<{ id: string }> }) {
  const { id } = await params;
  const { user, balance, locked, bank, transactions } = await staffLoad<CustomerDetail>(`/customers/${encodeURIComponent(id)}`);
  return (
    <>
      <h1 className="text-2xl font-semibold">{user.fullName ?? user.phone}</h1>
      <div className="mt-5 grid gap-6 xl:grid-cols-2">
        <dl className="divide-y divide-line rounded-xl bg-white px-5">
          {[
            ["Số điện thoại", user.phone],
            ["Email", user.email],
            ["Ngân hàng", bank ? `${bank.bankName}, ${bank.accountMasked}` : "Chưa liên kết"],
            ["Số dư ví", balance === null ? "Chưa mở ví" : formatMoney(balance)],
            ["Trạng thái ví", balance === null ? "Chưa mở ví" : locked ? "Đang khóa" : "Bình thường"],
          ].map(([name, value]) => (
            <div key={name} className="flex justify-between gap-6 py-3">
              <dt className="shrink-0 text-muted">{name}</dt>
              <dd className="min-w-0 text-right font-medium break-words">{value}</dd>
            </div>
          ))}
        </dl>
        {balance !== null && (
          <section className="rounded-xl bg-white p-5">
            <h2 className="font-semibold">{locked ? "Mở khóa ví" : "Tạm khóa ví"}</h2>
            <p className="mt-1 mb-4 text-sm text-muted">
              {locked
                ? "Khách dùng lại ví được ngay."
                : "Khách không chuyển, rút hay nhận tiền được. Tiền đang đi dở vẫn về đúng ví."}
            </p>
            <ActionForm
              key={String(locked)}
              action={setWalletLocked.bind(null, user.id, !locked)}
              buttons={[locked ? { label: "Mở khóa" } : { label: "Khóa ví", tone: "danger" }]}
              className="space-y-3"
            >
              <Field label="Lý do, được ghi vào nhật ký" name="reason" required maxLength={200} autoComplete="off" />
            </ActionForm>
          </section>
        )}
      </div>
      <h2 className="mt-8 mb-3 text-lg font-semibold">Giao dịch gần đây</h2>
      <TransactionsTable items={transactions} empty="Khách chưa có giao dịch nào." />
    </>
  );
}
