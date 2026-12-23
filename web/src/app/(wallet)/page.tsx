import { Download, Landmark, Send, Store } from "lucide-react";
import Link from "next/link";

import { Guilloche } from "@/components/guilloche";
import { TransactionList } from "@/components/transaction-list";
import { load } from "@/lib/api";
import { formatMoney, formatNumber } from "@/lib/format";
import type { Me, TransactionPage, Wallet } from "@/lib/types";

export default async function HomePage() {
  const [me, wallet, recent] = await Promise.all([
    load<Me>("/me"),
    load<Wallet>("/wallet"),
    load<TransactionPage>("/transactions?size=5"),
  ]);
  const usedPercent = Math.min(100, (wallet.monthlyUsed / wallet.monthlyLimit) * 100);
  return (
    <div className="grid grid-cols-[minmax(0,1fr)] gap-8 lg:grid-cols-[minmax(0,26rem)_minmax(0,1fr)] lg:gap-12">
      <div>
        <section className="relative overflow-hidden rounded-2xl bg-note-deep p-5 text-white">
          <Guilloche className="absolute -right-24 -bottom-32 size-96 [mask-image:linear-gradient(to_right,transparent_10%,#000_60%)] text-white/30" />
          <div className="relative">
            <h1 className="text-white/85">Số dư ví</h1>
            <p className="mt-1 text-4xl font-bold tracking-tight tabular-nums">
              {formatNumber(wallet.balance)}
              <span className="ml-1 text-2xl font-medium">đ</span>
            </p>
            <p className="mt-10 font-medium">{me.fullName}</p>
            <p className="text-white/85 tabular-nums">{me.phone}</p>
          </div>
        </section>
        <Link
          href="/transfer"
          className="mt-3 flex min-h-13 items-center justify-center gap-2 rounded-xl bg-note font-semibold text-white hover:bg-note-deep"
        >
          <Send aria-hidden className="size-5" />
          Chuyển tiền
        </Link>
        <div className="mt-2 grid grid-cols-3 gap-2">
          {[
            { href: "/top-up", label: "Nạp tiền", icon: Download },
            { href: "/withdraw", label: "Rút tiền", icon: Landmark },
            { href: "/shop", label: "Cửa hàng", icon: Store },
          ].map(({ href, label, icon: Icon }) => (
            <Link
              key={href}
              href={href}
              className="flex min-h-12 items-center justify-center gap-1.5 rounded-xl border border-line bg-white text-sm font-semibold hover:border-muted"
            >
              <Icon aria-hidden className="size-5 text-note" />
              {label}
            </Link>
          ))}
        </div>
        <section className="mt-6">
          <h2 className="text-sm text-muted">Hạn mức chuyển và trả tháng này</h2>
          <div className="mt-2 h-1.5 overflow-hidden rounded-full bg-line" aria-hidden>
            <div className="h-full rounded-full bg-lotus" style={{ width: `${usedPercent}%` }} />
          </div>
          <p className="mt-2 text-sm tabular-nums">
            Đã dùng {formatMoney(wallet.monthlyUsed)} trên {formatMoney(wallet.monthlyLimit)}
          </p>
          <Link href="/limits" className="inline-flex min-h-11 items-center text-sm font-medium text-note underline underline-offset-4">
            Xem hạn mức và phí
          </Link>
        </section>
      </div>
      <section>
        <div className="mb-3 flex items-baseline justify-between">
          <h2 className="text-lg font-semibold">Giao dịch gần đây</h2>
          {recent.next && (
            <Link href="/history" className="font-medium text-note underline underline-offset-4">
              Xem tất cả
            </Link>
          )}
        </div>
        {recent.items.length > 0 ? (
          <TransactionList items={recent.items} />
        ) : (
          <p className="text-muted">
            Chưa có giao dịch nào. Đưa số {me.phone} cho bạn bè để nhận tiền, hoặc nạp từ ngân hàng của bạn.
          </p>
        )}
      </section>
    </div>
  );
}
