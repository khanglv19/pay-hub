import type { Metadata } from "next";
import Link from "next/link";

import { TransactionList } from "@/components/transaction-list";
import { load } from "@/lib/api";
import type { TransactionPage } from "@/lib/types";

export const metadata: Metadata = { title: "Lịch sử" };

export default async function HistoryPage({ searchParams }: { searchParams: Promise<{ before?: string }> }) {
  const { before } = await searchParams;
  const cursor = before && /^\d+$/.test(before) ? `&before=${before}` : "";
  const page = await load<TransactionPage>(`/transactions?size=20${cursor}`);
  return (
    <div className="max-w-2xl">
      <h1 className="mb-5 text-2xl font-semibold">Lịch sử giao dịch</h1>
      {page.items.length > 0 ? (
        <TransactionList items={page.items} />
      ) : (
        <p className="text-muted">Chưa có giao dịch nào.</p>
      )}
      <div className="mt-6 flex gap-6 font-medium text-note underline underline-offset-4">
        {cursor && <Link href="/history">Về giao dịch mới nhất</Link>}
        {page.next && <Link href={`/history?before=${page.next}`}>Xem giao dịch cũ hơn</Link>}
      </div>
    </div>
  );
}
