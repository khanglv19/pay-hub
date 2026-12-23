import { randomUUID } from "node:crypto";

import type { Metadata } from "next";
import Link from "next/link";
import { redirect } from "next/navigation";

import { buttonStyle } from "@/components/ui";
import { api, load } from "@/lib/api";
import type { QrCode, Wallet } from "@/lib/types";

import { PayForm } from "./pay-form";

export const metadata: Metadata = { title: "Trả tiền" };

const CLOSED = {
  PAID: "Mã QR này đã được thanh toán.",
  EXPIRED: "Mã QR đã hết hạn. Nhờ cửa hàng tạo mã mới.",
};

export default async function PayPage({ params }: { params: Promise<{ code: string }> }) {
  const { code } = await params;
  const [result, wallet] = await Promise.all([
    api<QrCode>("GET", `/qr-codes/${encodeURIComponent(code)}`),
    load<Wallet>("/wallet"),
  ]);
  if (!result.ok && result.code !== "QR_NOT_FOUND") throw new Error(result.code);
  if (result.ok && result.data.own) redirect(result.data.amount === null ? "/shop" : `/shop/qr/${code}`);
  const problem = !result.ok ? result.message : result.data.status === "ACTIVE" ? undefined : CLOSED[result.data.status];
  return (
    <div className="max-w-md">
      {result.ok && !problem ? (
        <PayForm qr={result.data} balance={wallet.balance} idempotencyKey={randomUUID()} />
      ) : (
        <>
          <h1 className="text-2xl font-semibold">Không thanh toán được</h1>
          <p className="my-4">{problem}</p>
          <Link href="/pay" className={buttonStyle}>
            Quét mã khác
          </Link>
        </>
      )}
    </div>
  );
}
