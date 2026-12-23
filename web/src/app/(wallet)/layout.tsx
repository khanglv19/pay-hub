import { redirect } from "next/navigation";

import { Nav } from "@/components/nav";
import { load } from "@/lib/api";
import type { Me, Wallet } from "@/lib/types";

export default async function WalletLayout({ children }: { children: React.ReactNode }) {
  const me = await load<Me>("/me");
  if (me.status !== "ACTIVE") redirect("/onboarding");
  const wallet = await load<Wallet>("/wallet");
  return (
    <div className="lg:grid lg:min-h-dvh lg:grid-cols-[15rem_1fr]">
      <Nav />
      <main className="mx-auto w-full max-w-5xl px-4 pt-5 pb-28 lg:px-10 lg:py-10">
        {wallet.locked && (
          <p role="alert" className="mb-6 rounded-xl border border-danger bg-white p-4 font-medium text-danger">
            Ví của bạn đang bị tạm khóa nên chưa chuyển, rút hay nhận tiền được. Tiền trong ví vẫn còn nguyên. Nếu cần hỏi, hãy
            báo sự cố ở giao dịch gần nhất.
          </p>
        )}
        {children}
      </main>
    </div>
  );
}
