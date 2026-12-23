import type { Metadata } from "next";
import { redirect } from "next/navigation";

import { BankLinkSection } from "@/components/bank-link-section";
import { NewPin } from "@/components/new-pin";
import { createPin, logout } from "@/lib/actions";
import { load } from "@/lib/api";
import type { Me } from "@/lib/types";

import { KycForm } from "./kyc-form";

export const metadata: Metadata = { title: "Hoàn tất mở ví" };

const STEPS = {
  PENDING_KYC: { step: 1, title: "Xác minh danh tính" },
  PENDING_PIN: { step: 2, title: "Tạo mã PIN" },
  PENDING_LINK: { step: 3, title: "Liên kết ngân hàng" },
};

export default async function OnboardingPage() {
  const me = await load<Me>("/me");
  if (me.status === "ACTIVE") redirect("/");
  if (me.status === "LOCKED") redirect("/login");
  const { step, title } = STEPS[me.status];
  return (
    <main className="mx-auto max-w-sm px-5 py-10">
      <p className="text-sm text-muted">Bước {step} trên 3</p>
      <h1 className="mt-1 text-2xl font-semibold">{title}</h1>
      {step === 1 && (
        <>
          <p className="mt-3 rounded-xl border border-lotus/40 bg-white p-4 text-sm">
            Đây là bước xác minh giả lập của một dự án học tập. <strong>Đừng nhập số giấy tờ thật</strong>, hãy bịa một
            dãy 12 chữ số.
          </p>
          <KycForm fullName={me.fullName} />
        </>
      )}
      {step === 2 && (
        <>
          <p className="mt-2 mb-6 text-muted">Bạn sẽ nhập mã này mỗi lần chuyển, nạp hoặc rút tiền. Đừng dùng dãy số dễ đoán.</p>
          <NewPin save={createPin} />
        </>
      )}
      {step === 3 && (
        <>
          <p className="mt-2 mb-6 text-muted">
            Tiền nạp và rút sẽ đi qua tài khoản này. Tên chủ tài khoản phải là {me.fullName}.
          </p>
          <BankLinkSection />
        </>
      )}
      <form action={logout} className="mt-8">
        <button className="min-h-11 text-muted underline underline-offset-4">Để sau, đăng xuất</button>
      </form>
    </main>
  );
}
