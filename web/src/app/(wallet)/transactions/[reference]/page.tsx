import type { Metadata } from "next";
import Link from "next/link";
import { notFound } from "next/navigation";

import { buttonStyle } from "@/components/ui";
import { api } from "@/lib/api";
import { formatDay, formatMoney, formatNumber, formatTime } from "@/lib/format";
import type { Transaction } from "@/lib/types";

export const metadata: Metadata = { title: "Chi tiết giao dịch" };

const STATUS = {
  PROCESSING: "Đang xử lý",
  SUCCEEDED: "Thành công",
  FAILED: "Thất bại",
  NEEDS_REVIEW: "Đang kiểm tra",
};

export default async function TransactionPage({
  params,
  searchParams,
}: {
  params: Promise<{ reference: string }>;
  searchParams: Promise<{ new?: string }>;
}) {
  const [{ reference }, query] = await Promise.all([params, searchParams]);
  const result = await api<Transaction>("GET", `/transactions/${encodeURIComponent(reference)}`);
  if (!result.ok) {
    if (result.code === "TRANSACTION_NOT_FOUND") notFound();
    throw new Error(result.code);
  }
  const transaction = result.data;
  const incoming = transaction.direction === "IN";
  const rows = [
    [incoming ? "Từ" : "Đến", transaction.counterpartyName],
    ["Số điện thoại", transaction.counterpartyPhone],
    ["Lời nhắn", transaction.note ?? "Không có"],
    ["Phí", transaction.fee === 0 ? "Miễn phí" : formatMoney(transaction.fee)],
    ["Thời gian", `${formatTime(transaction.createdAt)}, ${formatDay(transaction.createdAt)}`],
    ["Mã giao dịch", transaction.reference],
  ];
  return (
    <div className="max-w-md">
      <article className="relative overflow-hidden rounded-t-2xl bg-white px-5 pt-6 pb-8 [mask:linear-gradient(#000_0_0)_top/100%_calc(100%-8px)_no-repeat,radial-gradient(circle_at_8px_0,#000_7px,#0000_7.5px)_bottom_left/16px_8px_repeat-x]">
        <h1 className="text-muted">{incoming ? "Đã nhận" : "Đã chuyển"}</h1>
        <p className="mt-1 text-4xl font-bold tracking-tight tabular-nums">
          {formatNumber(transaction.amount)}
          <span className="ml-1 text-2xl font-medium">đ</span>
        </p>
        <p
          className={`absolute top-6 right-5 -rotate-12 rounded-lg border-2 px-2.5 py-1 text-sm font-bold ${
            transaction.status === "SUCCEEDED" ? "border-in text-in" : "border-lotus text-lotus"
          } ${query.new ? "stamp" : ""}`}
        >
          {STATUS[transaction.status]}
        </p>
        <dl className="mt-6 divide-y divide-line border-t border-line">
          {rows.map(([name, value]) => (
            <div key={name} className="flex justify-between gap-6 py-3">
              <dt className="shrink-0 text-muted">{name}</dt>
              <dd className="min-w-0 text-right font-medium break-words">{value}</dd>
            </div>
          ))}
        </dl>
      </article>
      <Link href="/" className={`mt-5 ${buttonStyle}`}>
        Về ví
      </Link>
    </div>
  );
}
