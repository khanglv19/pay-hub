import { redirect } from "next/navigation";

import { Nav } from "@/components/nav";
import { load } from "@/lib/api";
import type { Me } from "@/lib/types";

export default async function WalletLayout({ children }: { children: React.ReactNode }) {
  const me = await load<Me>("/me");
  if (me.status !== "ACTIVE") redirect("/onboarding");
  return (
    <div className="lg:grid lg:min-h-dvh lg:grid-cols-[15rem_1fr]">
      <Nav />
      <main className="mx-auto w-full max-w-5xl px-4 pt-5 pb-28 lg:px-10 lg:py-10">{children}</main>
    </div>
  );
}
