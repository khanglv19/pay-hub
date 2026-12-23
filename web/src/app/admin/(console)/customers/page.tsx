import type { Metadata } from "next";
import Form from "next/form";
import Link from "next/link";

import { Badge } from "@/components/admin/badge";
import { Table } from "@/components/admin/table";
import { Button, Field } from "@/components/ui";
import type { Customer } from "@/lib/admin-types";
import { staffLoad } from "@/lib/api";

export const metadata: Metadata = { title: "Khách hàng" };

export default async function CustomersPage({ searchParams }: { searchParams: Promise<{ q?: string }> }) {
  const { q = "" } = await searchParams;
  const customers = await staffLoad<Customer[]>(`/customers?q=${encodeURIComponent(q)}`);
  return (
    <>
      <h1 className="text-2xl font-semibold">Khách hàng</h1>
      <Form action="/admin/customers" className="my-5 grid max-w-xl items-end gap-3 sm:grid-cols-[minmax(0,1fr)_7rem]">
        <Field label="Số điện thoại, email hoặc họ tên" name="q" type="search" defaultValue={q} />
        <Button>Tìm</Button>
      </Form>
      <Table
        empty="Không có khách hàng nào khớp."
        columns={[{ label: "Số điện thoại" }, { label: "Họ và tên" }, { label: "Email" }, { label: "Tài khoản" }]}
        rows={customers.map((customer) => ({
          key: customer.id,
          cells: [
            <Link key="phone" href={`/admin/customers/${customer.id}`} className="font-medium text-note tabular-nums underline underline-offset-4">
              {customer.phone}
            </Link>,
            customer.fullName,
            customer.email,
            <Badge key="status" tone={customer.active ? "good" : "quiet"}>
              {customer.active ? "Đang dùng" : "Chưa mở xong"}
            </Badge>,
          ],
        }))}
      />
    </>
  );
}
