import type { Metadata } from "next";
import Link from "next/link";

import { ActionForm } from "@/components/admin/action-form";
import { Badge } from "@/components/admin/badge";
import { Table } from "@/components/admin/table";
import { decideAdjustment } from "@/lib/admin-actions";
import type { Adjustment, Staff } from "@/lib/admin-types";
import { staffLoad } from "@/lib/api";
import { formatDay, formatMoney } from "@/lib/format";

import { NewAdjustment } from "./new-adjustment";

export const metadata: Metadata = { title: "Điều chỉnh" };

const STATUS = {
  PENDING: { label: "Chờ duyệt", tone: "waiting" },
  APPROVED: { label: "Đã duyệt", tone: "good" },
  REJECTED: { label: "Từ chối", tone: "bad" },
} as const;

type Search = { mismatchId?: string; amount?: string; direction?: string };

export default async function AdjustmentsPage({ searchParams }: { searchParams: Promise<Search> }) {
  const [me, items, search] = await Promise.all([
    staffLoad<Staff>("/me"),
    staffLoad<Adjustment[]>("/adjustments"),
    searchParams,
  ]);
  return (
    <>
      <h1 className="text-2xl font-semibold">Điều chỉnh số dư</h1>
      <p className="mt-1 mb-5 text-muted">Một người lập phiếu, một kế toán khác duyệt thì tiền mới di chuyển.</p>
      {me.role !== "ADMIN" && (
        <details className="mb-6 max-w-3xl rounded-xl bg-white p-5" open={Boolean(search.mismatchId)}>
          <summary className="cursor-pointer font-semibold">Lập phiếu mới</summary>
          <NewAdjustment
            mismatchId={search.mismatchId}
            amount={Number(search.amount) || 0}
            direction={search.direction === "DEBIT" ? "DEBIT" : "CREDIT"}
          />
        </details>
      )}
      <Table
        empty="Chưa có phiếu nào."
        columns={[
          { label: "Phiếu" },
          { label: "Khách" },
          { label: "Số tiền", numeric: true },
          { label: "Lý do" },
          { label: "Người lập" },
          { label: "Trạng thái" },
          { label: "Xử lý" },
        ]}
        rows={items.map((item) => ({
          key: item.id,
          cells: [
            <>
              <span className="block tabular-nums">{item.id}</span>
              <span className="block text-muted">{formatDay(item.createdAt)}</span>
            </>,
            <>
              <span className="block">{item.customerName}</span>
              <span className="block text-muted tabular-nums">{item.customerPhone}</span>
            </>,
            <span key="amount" className={`font-semibold ${item.direction === "CREDIT" ? "text-in" : "text-danger"}`}>
              {item.direction === "CREDIT" ? "+" : "−"}
              {formatMoney(item.amount)}
            </span>,
            <>
              <span className="block">{item.reason}</span>
              <span className="block text-muted">
                {item.counterpart === "BANK_ESCROW" ? "Tiền ở ngân hàng" : "Doanh thu phí PayHub"}
                {item.mismatchId && `, sai lệch ${item.mismatchId}`}
              </span>
            </>,
            item.creatorName,
            <Badge key="status" tone={STATUS[item.status].tone}>
              {STATUS[item.status].label}
            </Badge>,
            item.status !== "PENDING" ? (
              <>
                <span className="block">{item.deciderName}</span>
                {item.transactionRef && (
                  <Link href={`/admin/transactions/${item.transactionRef}`} className="text-note underline underline-offset-4">
                    {item.transactionRef}
                  </Link>
                )}
              </>
            ) : me.role !== "ACCOUNTANT" ? (
              "Chờ kế toán"
            ) : me.id === item.createdBy ? (
              "Cần kế toán khác duyệt"
            ) : (
              <ActionForm
                action={decideAdjustment.bind(null, item.id)}
                buttons={[
                  { label: "Duyệt", name: "decision", value: "approve" },
                  { label: "Từ chối", tone: "plain", name: "decision", value: "reject" },
                ]}
              />
            ),
          ],
        }))}
      />
    </>
  );
}
