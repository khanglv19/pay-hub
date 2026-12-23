import type { Metadata } from "next";
import { redirect } from "next/navigation";

import { VerifyForm } from "./verify-form";

export const metadata: Metadata = { title: "Xác minh email" };

export default async function VerifyPage({ searchParams }: { searchParams: Promise<{ phone?: string }> }) {
  const { phone } = await searchParams;
  if (!phone) redirect("/register");
  return (
    <>
      <h1 className="text-2xl font-semibold">Nhập mã trong email</h1>
      <p className="mt-2 text-muted">Mã gồm 6 chữ số, có hiệu lực trong 5 phút.</p>
      <VerifyForm phone={phone} />
    </>
  );
}
