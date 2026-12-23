import type { Metadata } from "next";
import { redirect } from "next/navigation";

import { NewPin } from "@/components/new-pin";
import { createPin, logout } from "@/lib/actions";
import { load } from "@/lib/api";
import type { Me } from "@/lib/types";

import { KycForm } from "./kyc-form";

export const metadata: Metadata = { title: "Hoàn tất mở ví" };

export default async function OnboardingPage() {
  const me = await load<Me>("/me");
  if (me.status === "ACTIVE") redirect("/");
  const kyc = me.status === "PENDING_KYC";
  return (
    <main className="mx-auto max-w-sm px-5 py-10">
      <p className="text-sm text-muted">Bước {kyc ? "1" : "2"} trên 2</p>
      <h1 className="mt-1 text-2xl font-semibold">{kyc ? "Xác minh danh tính" : "Tạo mã PIN"}</h1>
      {kyc ? (
        <>
          <p className="mt-3 rounded-xl border border-lotus/40 bg-white p-4 text-sm">
            Đây là bước xác minh giả lập của một dự án học tập. <strong>Đừng nhập số giấy tờ thật</strong>, hãy bịa một
            dãy 12 chữ số.
          </p>
          <KycForm fullName={me.fullName} />
        </>
      ) : (
        <>
          <p className="mt-2 mb-6 text-muted">Bạn sẽ nhập mã này mỗi lần chuyển tiền. Đừng dùng dãy số dễ đoán.</p>
          <NewPin save={createPin} />
        </>
      )}
      <form action={logout} className="mt-8">
        <button className="min-h-11 text-muted underline underline-offset-4">Để sau, đăng xuất</button>
      </form>
    </main>
  );
}
