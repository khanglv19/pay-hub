import type { Metadata } from "next";
import Form from "next/form";
import Link from "next/link";

import { TransactionsTable } from "@/components/admin/transactions-table";
import { Button, Field, Select } from "@/components/ui";
import type { TransactionRecord } from "@/lib/admin-types";
import { staffLoad } from "@/lib/api";
import { STATUS_LABEL, TYPE_LABEL } from "@/lib/transaction";

export const metadata: Metadata = { title: "Giao dịch" };

const PAGE_SIZE = 50;

type Search = { q?: string; type?: string; status?: string; before?: string };

function queryOf(search: Search): string {
  return new URLSearchParams(Object.entries(search).filter(([, value]) => value)).toString();
}

export default async function TransactionsPage({ searchParams }: { searchParams: Promise<Search> }) {
  const { q, type, status, before } = await searchParams;
  const items = await staffLoad<TransactionRecord[]>(`/transactions?${queryOf({ q, type, status, before })}`);
  return (
    <>
      <h1 className="text-2xl font-semibold">Giao dịch</h1>
      <Form action="/admin/transactions" className="my-5 grid items-end gap-3 sm:grid-cols-[minmax(0,1fr)_12rem_12rem_7rem]">
        <Field label="Mã giao dịch hoặc số điện thoại" name="q" type="search" defaultValue={q} />
        <Select label="Loại" name="type" defaultValue={type}>
          <option value="">Tất cả</option>
          {Object.entries(TYPE_LABEL).map(([value, label]) => (
            <option key={value} value={value}>
              {label}
            </option>
          ))}
        </Select>
        <Select label="Trạng thái" name="status" defaultValue={status}>
          <option value="">Tất cả</option>
          {Object.entries(STATUS_LABEL).map(([value, label]) => (
            <option key={value} value={value}>
              {label}
            </option>
          ))}
        </Select>
        <Button>Tìm</Button>
      </Form>
      <TransactionsTable items={items} empty="Không có giao dịch nào khớp." />
      {items.length === PAGE_SIZE && (
        <Link
          href={`/admin/transactions?${queryOf({ q, type, status, before: String(items[PAGE_SIZE - 1].id) })}`}
          className="mt-4 inline-flex min-h-11 items-center font-medium text-note underline underline-offset-4"
        >
          Xem giao dịch cũ hơn
        </Link>
      )}
    </>
  );
}
