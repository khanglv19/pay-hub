import type { Metadata } from "next";
import Link from "next/link";

import { ActionForm } from "@/components/admin/action-form";
import { Badge } from "@/components/admin/badge";
import { Table } from "@/components/admin/table";
import { Field } from "@/components/ui";
import { reconcile, resolveMismatch } from "@/lib/admin-actions";
import type { Mismatch, ReconciliationRun, Staff } from "@/lib/admin-types";
import { staffLoad } from "@/lib/api";
import { formatMoney, formatPlainDay, vietnamDate } from "@/lib/format";

export const metadata: Metadata = { title: "Đối soát" };

const KIND = {
  BANK_ONLY: "Chỉ ngân hàng có",
  PAYHUB_ONLY: "Chỉ PayHub có",
  AMOUNT_DIFF: "Lệch số tiền",
  DUPLICATE_LINE: "Sao kê ghi hai lần",
};
const STATUS = {
  WAITING: { label: "Chờ sao kê hôm sau", tone: "quiet" },
  OPEN: { label: "Cần xử lý", tone: "waiting" },
  RESOLVED: { label: "Đã xử lý", tone: "good" },
} as const;

const money = (value: number | null) => (value === null ? "Không có" : formatMoney(value));

/** Phiếu gợi ý để PayHub khớp với ngân hàng; kế toán vẫn kiểm tra chiều tiền trước khi lập. */
function adjustmentLink(mismatch: Mismatch): string {
  const difference = Math.abs((mismatch.bankAmount ?? 0) - (mismatch.payhubAmount ?? 0));
  return `/admin/adjustments?${new URLSearchParams({ mismatchId: String(mismatch.id), amount: String(difference) })}`;
}

export default async function ReconciliationPage() {
  const [me, runs, mismatches] = await Promise.all([
    staffLoad<Staff>("/me"),
    staffLoad<ReconciliationRun[]>("/reconciliations"),
    staffLoad<Mismatch[]>("/mismatches"),
  ]);
  const yesterday = vietnamDate(-1);
  const accountant = me.role === "ACCOUNTANT";
  return (
    <>
      <h1 className="text-2xl font-semibold">Đối soát với ngân hàng</h1>
      <p className="mt-1 text-muted">Tự chạy lúc 1 giờ sáng cho ngày hôm trước. Chạy lại một ngày không tạo sai lệch trùng.</p>
      {accountant && (
        <ActionForm action={reconcile} buttons={[{ label: "Đối soát ngày này" }]} doneText="Đã đối soát xong." className="mt-5 max-w-xs space-y-3">
          <Field label="Ngày sao kê" name="date" type="date" required defaultValue={yesterday} max={yesterday} />
        </ActionForm>
      )}
      <h2 className="mt-8 mb-3 text-lg font-semibold">Sai lệch</h2>
      <Table
        empty="Không có sai lệch nào."
        columns={[
          { label: "Số" },
          { label: "Ngày" },
          { label: "Mã giao dịch" },
          { label: "Loại" },
          { label: "Ngân hàng", numeric: true },
          { label: "PayHub", numeric: true },
          { label: "Trạng thái" },
          { label: "Xử lý" },
        ]}
        rows={mismatches.map((item) => ({
          key: item.id,
          cells: [
            item.id,
            formatPlainDay(item.statementDate),
            <Link key="ref" href={`/admin/transactions?q=${encodeURIComponent(item.reference)}`} className="text-note underline underline-offset-4">
              {item.reference}
            </Link>,
            KIND[item.kind],
            money(item.bankAmount),
            money(item.payhubAmount),
            <Badge key="status" tone={STATUS[item.status].tone}>
              {STATUS[item.status].label}
            </Badge>,
            item.status === "RESOLVED" ? (
              item.resolution
            ) : item.status === "OPEN" && accountant ? (
              <div className="min-w-56 space-y-2">
                <ActionForm action={resolveMismatch.bind(null, item.id)} buttons={[{ label: "Đánh dấu đã xử lý", tone: "plain" }]} className="space-y-2">
                  <Field label="Cách xử lý" name="resolution" required maxLength={200} autoComplete="off" />
                </ActionForm>
                <Link href={adjustmentLink(item)} className="inline-block text-note underline underline-offset-4">
                  Lập phiếu điều chỉnh
                </Link>
              </div>
            ) : (
              ""
            ),
          ],
        }))}
      />
      <h2 className="mt-8 mb-3 text-lg font-semibold">Các lần chạy</h2>
      <Table
        empty="Chưa chạy lần nào."
        columns={[
          { label: "Ngày sao kê" },
          { label: "Kết quả" },
          { label: "Số dòng", numeric: true },
          { label: "Khớp", numeric: true },
          { label: "Tự chốt", numeric: true },
          { label: "Sai lệch", numeric: true },
          { label: "Tiền ở ngân hàng", numeric: true },
          { label: "Tổng số dư ví", numeric: true },
        ]}
        rows={runs.map((run) => {
          const healthy = !run.mismatchCount && !run.unbalancedJournals && !run.driftedWallets;
          return {
            key: run.id,
            cells: [
              formatPlainDay(run.statementDate),
              run.status === "DONE" ? (
                <Badge key="result" tone={healthy ? "good" : "waiting"}>
                  {healthy ? "Khớp hết" : "Có sai lệch"}
                </Badge>
              ) : (
                <Badge key="result" tone={run.status === "FAILED" ? "bad" : "quiet"}>
                  {run.status === "FAILED" ? "Không chạy được" : "Đang chạy"}
                </Badge>
              ),
              run.lineCount,
              run.matchedCount,
              run.autoSettledCount,
              run.mismatchCount,
              run.bankBalance !== null && formatMoney(run.bankBalance),
              run.walletTotal !== null && formatMoney(run.walletTotal),
            ],
          };
        })}
      />
    </>
  );
}
