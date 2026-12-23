import type { Metadata } from "next";

import { AdminNav } from "@/components/admin/admin-nav";
import { staffLogout } from "@/lib/admin-actions";
import { ROLE_LABEL, type Staff } from "@/lib/admin-types";
import { staffLoad } from "@/lib/api";

export const metadata: Metadata = { title: { default: "Vận hành", template: "%s | PayHub vận hành" } };

export default async function ConsoleLayout({ children }: { children: React.ReactNode }) {
  const me = await staffLoad<Staff>("/me");
  return (
    <div className="lg:grid lg:min-h-dvh lg:grid-cols-[14rem_minmax(0,1fr)]">
      <header className="flex flex-col gap-4 bg-note-deep p-4 text-white lg:py-8">
        <p className="px-3 text-xl font-bold tracking-tight">PayHub vận hành</p>
        <AdminNav role={me.role} />
        <div className="flex items-center justify-between gap-4 px-3 lg:mt-auto lg:block">
          <p>
            <span className="block font-medium">{me.fullName}</span>
            <span className="text-sm text-white/85">{ROLE_LABEL[me.role]}</span>
          </p>
          <form action={staffLogout}>
            <button className="min-h-11 font-medium underline underline-offset-4">Đăng xuất</button>
          </form>
        </div>
      </header>
      <main className="min-w-0 px-4 py-6 lg:px-10 lg:py-8">{children}</main>
    </div>
  );
}
