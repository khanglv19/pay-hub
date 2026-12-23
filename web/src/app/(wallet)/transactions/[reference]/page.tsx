import type { Metadata } from "next";
import Link from "next/link";
import { notFound } from "next/navigation";

import { RefreshWhileWaiting } from "@/components/refresh-while-waiting";
import { buttonStyle } from "@/components/ui";
import { api, load } from "@/lib/api";
import { formatDay, formatMoney, formatNumber, formatTime } from "@/lib/format";
import { STATUS_LABEL } from "@/lib/transaction";
import type { Dispute, Transaction } from "@/lib/types";

import { DisputeSection } from "./dispute-section";
import { Refund } from "./refund";

export const metadata: Metadata = { title: "Chi tiết giao dịch" };

const STAMP = {
  PROCESSING: "border-lotus text-lotus",
  SUCCEEDED: "border-in text-in",
  FAILED: "border-danger text-danger",
  NEEDS_REVIEW: "border-lotus text-lotus",
};

const TITLE = {
  TRANSFER: { IN: "Đã nhận", OUT: "Đã chuyển" },
  TOP_UP: { IN: "Nạp tiền", OUT: "Nạp tiền" },
  WITHDRAWAL: { IN: "Rút tiền", OUT: "Rút tiền" },
  QR_PAYMENT: { IN: "Khách trả qua QR", OUT: "Đã trả cửa hàng" },
  REFUND: { IN: "Được hoàn tiền", OUT: "Đã hoàn tiền" },
  ADJUSTMENT: { IN: "PayHub điều chỉnh cộng", OUT: "PayHub điều chỉnh trừ" },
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
  const disputes = await load<Dispute[]>(`/disputes?reference=${encodeURIComponent(reference)}`);
  const incoming = transaction.direction === "IN";
  const bank = transaction.type === "TOP_UP" || transaction.type === "WITHDRAWAL";
  const adjustment = transaction.type === "ADJUSTMENT";
  const rows = [
    [incoming ? "Từ" : "Đến", transaction.counterpartyName],
    ...(adjustment ? [] : [[bank ? "Số tài khoản" : "Số điện thoại", transaction.counterpartyAccount]]),
    ...(bank ? [] : [[adjustment ? "Lý do" : "Nội dung", transaction.note ?? "Không có"]]),
    ...(adjustment ? [] : [["Phí", transaction.fee === 0 ? "Miễn phí" : formatMoney(transaction.fee)]]),
    ...(transaction.fee > 0 && transaction.type === "QR_PAYMENT"
      ? [["Thực nhận", formatMoney(transaction.amount - transaction.fee)]]
      : []),
    ["Thời gian", `${formatTime(transaction.createdAt)}, ${formatDay(transaction.createdAt)}`],
    ["Mã giao dịch", transaction.reference],
  ];
  return (
    <div className="max-w-md">
      <article className="relative overflow-hidden rounded-t-2xl bg-white px-5 pt-6 pb-8 [mask:linear-gradient(#000_0_0)_top/100%_calc(100%-8px)_no-repeat,radial-gradient(circle_at_8px_0,#000_7px,#0000_7.5px)_bottom_left/16px_8px_repeat-x]">
        <h1 className="text-muted">{TITLE[transaction.type][transaction.direction]}</h1>
        <p className="mt-1 text-4xl font-bold tracking-tight tabular-nums">
          {formatNumber(transaction.amount)}
          <span className="ml-1 text-2xl font-medium">đ</span>
        </p>
        <p
          className={`absolute top-4 right-5 -rotate-12 rounded-lg border-2 px-2.5 py-1 text-sm font-bold ${
            STAMP[transaction.status]
          } ${query.new ? "stamp" : ""}`}
        >
          {STATUS_LABEL[transaction.status]}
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
      {transaction.status === "PROCESSING" && (
        <p role="status" className="mt-4">
          <RefreshWhileWaiting />
          {incoming
            ? "Đang chờ ngân hàng xác nhận. Tiền sẽ vào ví ngay khi xong."
            : "Ngân hàng đang chuyển tiền. Bạn có thể rời trang này, PayHub sẽ báo qua email."}
        </p>
      )}
      {transaction.status === "NEEDS_REVIEW" && (
        <p className="mt-4">Ngân hàng trả lời chậm hơn bình thường. PayHub đang kiểm tra và sẽ báo qua email.</p>
      )}
      {transaction.failureReason && (
        <p className="mt-4">
          {transaction.failureReason} {incoming ? "Ví của bạn không thay đổi." : "Tiền và phí đã về lại ví."}
        </p>
      )}
      {transaction.refundedRef && (
        <p className="mt-4">
          Đã hoàn tiền,{" "}
          <Link href={`/transactions/${transaction.refundedRef}`} className="font-medium text-note underline underline-offset-4">
            xem giao dịch hoàn
          </Link>
          .
        </p>
      )}
      {transaction.originalRef && (
        <p className="mt-4">
          Hoàn cho{" "}
          <Link href={`/transactions/${transaction.originalRef}`} className="font-medium text-note underline underline-offset-4">
            giao dịch {transaction.originalRef}
          </Link>
          .
        </p>
      )}
      {transaction.refundable && <Refund reference={transaction.reference} amount={transaction.amount} />}
      <DisputeSection reference={transaction.reference} disputes={disputes} />
      <Link href="/" className={`mt-5 ${buttonStyle}`}>
        Về ví
      </Link>
    </div>
  );
}
