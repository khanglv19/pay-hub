import type { Metadata } from "next";
import Link from "next/link";
import { notFound } from "next/navigation";

import { QrImage } from "@/components/qr-image";
import { RefreshWhileWaiting } from "@/components/refresh-while-waiting";
import { buttonStyle } from "@/components/ui";
import { api } from "@/lib/api";
import { formatMoney, formatTime } from "@/lib/format";
import { requestOrigin } from "@/lib/origin";
import { paymentUrl } from "@/lib/qr";
import type { QrCode } from "@/lib/types";

export const metadata: Metadata = { title: "Mã QR cho đơn hàng" };

export default async function ShopQrPage({ params }: { params: Promise<{ code: string }> }) {
  const { code } = await params;
  const [result, origin] = await Promise.all([
    api<QrCode>("GET", `/qr-codes/${encodeURIComponent(code)}`),
    requestOrigin(),
  ]);
  if (!result.ok) {
    if (result.code === "QR_NOT_FOUND") notFound();
    throw new Error(result.code);
  }
  const qr = result.data;
  if (!qr.own || qr.amount === null) notFound();
  return (
    <div className="max-w-sm">
      <h1 className="text-3xl font-bold tracking-tight tabular-nums">{formatMoney(qr.amount)}</h1>
      <p className="mt-1 text-muted">{qr.description ?? qr.shopName}</p>
      {qr.status === "ACTIVE" && (
        <>
          <RefreshWhileWaiting />
          <div className="mt-5 rounded-2xl bg-white p-5 text-center">
            <QrImage text={paymentUrl(origin, qr.code)} label={`Mã QR trả ${formatMoney(qr.amount)}`} className="w-full" />
            <p className="font-mono text-sm">{qr.code}</p>
          </div>
          <p role="status" className="mt-4">
            Đang chờ khách trả{qr.expiresAt && `, mã hết hạn lúc ${formatTime(qr.expiresAt)}`}.
          </p>
        </>
      )}
      {qr.status === "PAID" && (
        <p role="status" className="mt-5 rounded-2xl bg-white p-5 text-lg font-semibold text-in">
          Khách đã trả tiền
        </p>
      )}
      {qr.status === "EXPIRED" && <p className="mt-5">Mã đã hết hạn và chưa có ai trả.</p>}
      {qr.paidRef && (
        <Link href={`/transactions/${qr.paidRef}`} className={`mt-5 ${buttonStyle}`}>
          Xem giao dịch
        </Link>
      )}
      <Link href="/shop" className="mt-3 inline-flex min-h-11 items-center font-medium text-note underline underline-offset-4">
        Tạo mã khác
      </Link>
    </div>
  );
}
