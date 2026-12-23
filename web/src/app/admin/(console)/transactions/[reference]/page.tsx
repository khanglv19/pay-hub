import type { Metadata } from "next";
import Link from "next/link";
import { notFound } from "next/navigation";

import { Table } from "@/components/admin/table";
import { TransactionStatus } from "@/components/admin/transactions-table";
import type { Journal, TransactionRecord } from "@/lib/admin-types";
import { staffApi } from "@/lib/api";
import { formatDay, formatMoney, formatTime } from "@/lib/format";
import { TYPE_LABEL } from "@/lib/transaction";

export const metadata: Metadata = { title: "Chi tiết giao dịch" };

const ACCOUNT_LABEL: Record<string, string> = {
  BANK_ESCROW: "Tài khoản đảm bảo ở ngân hàng",
  PAYOUT_CLEARING: "Tiền đang rút dở",
  FEE_REVENUE: "Doanh thu phí",
};

const time = (iso: string) => `${formatDay(iso)} ${formatTime(iso)}`;

export default async function TransactionPage({ params }: { params: Promise<{ reference: string }> }) {
  const { reference } = await params;
  const result = await staffApi<{ transaction: TransactionRecord; journals: Journal[] }>(
    "GET",
    `/transactions/${encodeURIComponent(reference)}`,
  );
  if (!result.ok) {
    if (result.code === "TRANSACTION_NOT_FOUND") notFound();
    throw new Error(result.code);
  }
  const { transaction, journals } = result.data;
  const party = (id: number | null, name: string, account: string) =>
    id ? (
      <Link href={`/admin/customers/${id}`} className="text-note underline underline-offset-4">
        {name}, {account}
      </Link>
    ) : name === account ? (
      name
    ) : (
      `${name}, ${account}`
    );
  const related = (other: string) => (
    <Link href={`/admin/transactions/${other}`} className="text-note underline underline-offset-4">
      {other}
    </Link>
  );
  const rows: [string, React.ReactNode][] = [
    ["Loại", TYPE_LABEL[transaction.type]],
    ["Trạng thái", <TransactionStatus key="status" status={transaction.status} />],
    ["Số tiền", formatMoney(transaction.amount)],
    ["Phí", formatMoney(transaction.fee)],
    ["Từ", party(transaction.senderId, transaction.senderName, transaction.senderAccount)],
    ["Đến", party(transaction.receiverId, transaction.receiverName, transaction.receiverAccount)],
    ["Tạo lúc", time(transaction.createdAt)],
    ["Xong lúc", transaction.completedAt ? time(transaction.completedAt) : "Chưa xong"],
  ];
  if (transaction.note) rows.push(["Nội dung", transaction.note]);
  if (transaction.failureReason) rows.push(["Lý do thất bại", transaction.failureReason]);
  if (transaction.originalRef) rows.push(["Hoàn cho", related(transaction.originalRef)]);
  if (transaction.refundedRef) rows.push(["Đã hoàn bằng", related(transaction.refundedRef)]);
  return (
    <>
      <h1 className="text-2xl font-semibold">{transaction.reference}</h1>
      <dl className="mt-5 max-w-2xl divide-y divide-line rounded-xl bg-white px-5">
        {rows.map(([name, value]) => (
          <div key={name} className="flex justify-between gap-6 py-3">
            <dt className="shrink-0 text-muted">{name}</dt>
            <dd className="min-w-0 text-right font-medium break-words">{value}</dd>
          </div>
        ))}
      </dl>
      <h2 className="mt-8 text-lg font-semibold">Bút toán trên sổ cái</h2>
      {journals.length === 0 && <p className="mt-2 text-muted">Chưa ghi sổ, nên chưa có đồng nào di chuyển.</p>}
      {journals.map((journal) => (
        <section key={journal.reference} className="mt-3 max-w-3xl">
          <h3 className="mb-2 text-sm text-muted">
            {journal.reference}, ghi lúc {time(journal.postedAt)}
          </h3>
          <Table
            empty=""
            columns={[
              { label: "Tài khoản" },
              { label: "Nợ", numeric: true },
              { label: "Có", numeric: true },
              { label: "Số dư sau", numeric: true },
            ]}
            rows={journal.entries.map((entry, i) => ({
              key: i,
              cells: [
                ACCOUNT_LABEL[entry.account] ?? accountOf(entry.account, transaction),
                entry.side === "D" ? formatMoney(entry.amount) : "",
                entry.side === "C" ? formatMoney(entry.amount) : "",
                entry.balanceAfter === null ? "" : formatMoney(entry.balanceAfter),
              ],
            }))}
          />
        </section>
      ))}
    </>
  );
}

function accountOf(account: string, transaction: TransactionRecord): string {
  if (account === `WALLET:${transaction.senderId}`) return `Ví ${transaction.senderName}`;
  if (account === `WALLET:${transaction.receiverId}`) return `Ví ${transaction.receiverName}`;
  return account;
}
