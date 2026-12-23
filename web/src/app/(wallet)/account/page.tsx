import type { Metadata } from "next";
import Link from "next/link";

import { logout } from "@/lib/actions";
import { load } from "@/lib/api";
import type { LinkedAccount, Me } from "@/lib/types";

import { ResetPin } from "./reset-pin";

export const metadata: Metadata = { title: "Tài khoản" };

export default async function AccountPage() {
  const [me, linked] = await Promise.all([load<Me>("/me"), load<LinkedAccount | undefined>("/linked-account")]);
  return (
    <div className="max-w-md">
      <h1 className="text-2xl font-semibold">Tài khoản</h1>
      <dl className="mt-5 divide-y divide-line border-y border-line">
        {[
          ["Họ và tên", me.fullName],
          ["Số điện thoại", me.phone],
          ["Email", me.email],
        ].map(([name, value]) => (
          <div key={name} className="flex justify-between gap-6 py-3">
            <dt className="shrink-0 text-muted">{name}</dt>
            <dd className="min-w-0 text-right font-medium break-words">{value}</dd>
          </div>
        ))}
      </dl>
      <h2 className="mt-8 mb-1 text-lg font-semibold">Ngân hàng liên kết</h2>
      <p>{linked ? `${linked.bankName}, ${linked.accountMasked}` : "Chưa liên kết ngân hàng nào."}</p>
      <Link href="/bank" className="inline-flex min-h-11 items-center font-medium text-note underline underline-offset-4">
        {linked ? "Đổi ngân hàng" : "Liên kết ngân hàng"}
      </Link>
      <h2 className="mt-6 mb-1 text-lg font-semibold">Mã PIN</h2>
      <ResetPin />
      <form action={logout} className="mt-10">
        <button className="min-h-12 w-full rounded-xl border border-line bg-white font-semibold hover:border-muted">
          Đăng xuất
        </button>
      </form>
    </div>
  );
}
