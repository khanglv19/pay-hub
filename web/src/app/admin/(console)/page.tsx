import Link from "next/link";

import { VolumeChart } from "@/components/admin/volume-chart";
import type { Overview } from "@/lib/admin-types";
import { staffLoad } from "@/lib/api";
import { formatMoney, formatPlainDay } from "@/lib/format";

export default async function OverviewPage() {
  const overview = await staffLoad<Overview>("/overview");
  const surplus = overview.bankEscrow - overview.walletTotal - overview.payoutClearing - overview.feeRevenue;
  const todo = [
    { href: "/admin/disputes", label: "Khiếu nại chờ trả lời", count: overview.openDisputes },
    { href: "/admin/adjustments", label: "Phiếu điều chỉnh chờ duyệt", count: overview.pendingAdjustments },
    { href: "/admin/reconciliation", label: "Sai lệch đối soát chưa xử lý", count: overview.openMismatches },
    { href: "/admin/transactions?status=NEEDS_REVIEW", label: "Giao dịch ngân hàng cần kiểm tra", count: overview.needsReview },
  ];
  return (
    <>
      <h1 className="text-2xl font-semibold">Tổng quan</h1>
      <div className="mt-6 grid grid-cols-[minmax(0,1fr)] gap-6 xl:grid-cols-[minmax(0,1fr)_22rem]">
        <VolumeChart days={overview.days} />
        <section className="rounded-xl bg-white p-5">
          <h2 className="font-semibold">Việc cần làm</h2>
          <ul className="mt-2 divide-y divide-line">
            {todo.map((item) => (
              <li key={item.href}>
                <Link href={item.href} className="flex min-h-12 items-center justify-between gap-4 hover:underline">
                  {item.label}
                  <span className={`text-lg font-bold tabular-nums ${item.count > 0 ? "text-lotus" : "text-muted"}`}>{item.count}</span>
                </Link>
              </li>
            ))}
          </ul>
        </section>
        <section className="rounded-xl bg-white p-5">
          <h2 className="font-semibold">Tiền thật có đủ trả khách không?</h2>
          <dl className="mt-3 divide-y divide-line">
            {[
              ["Tiền ở tài khoản đảm bảo", overview.bankEscrow],
              ["Trừ số dư mọi ví", overview.walletTotal],
              ["Trừ tiền đang rút dở", overview.payoutClearing],
              ["Trừ phí PayHub đã thu", overview.feeRevenue],
            ].map(([name, value]) => (
              <div key={name} className="flex justify-between gap-6 py-2.5">
                <dt>{name}</dt>
                <dd className="tabular-nums">{formatMoney(Number(value))}</dd>
              </div>
            ))}
            <div className="flex justify-between gap-6 py-2.5 font-semibold">
              <dt>Còn lại, phải bằng 0</dt>
              <dd className={`tabular-nums ${surplus === 0 ? "text-in" : "text-danger"}`}>{formatMoney(surplus)}</dd>
            </div>
          </dl>
        </section>
        <section className="rounded-xl bg-white p-5">
          <h2 className="font-semibold">Đối soát gần nhất</h2>
          {overview.lastRun ? (
            <p className="mt-2">
              Ngày {formatPlainDay(overview.lastRun.statementDate)}: khớp {overview.lastRun.matchedCount ?? 0} trên{" "}
              {overview.lastRun.lineCount ?? 0} dòng sao kê.
            </p>
          ) : (
            <p className="mt-2 text-muted">Chưa chạy lần nào. Hệ thống tự chạy lúc 1 giờ sáng mỗi ngày.</p>
          )}
        </section>
      </div>
    </>
  );
}
