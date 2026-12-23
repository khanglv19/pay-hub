import type { Metadata } from "next";

import { StaffLoginForm } from "./staff-login-form";

export const metadata: Metadata = { title: "Đăng nhập nhân viên" };

export default async function StaffLoginPage({ searchParams }: { searchParams: Promise<{ expired?: string }> }) {
  const { expired } = await searchParams;
  return (
    <main className="grid min-h-dvh place-items-center bg-note-deep px-5">
      <div className="w-full max-w-sm rounded-2xl bg-paper p-6">
        <h1 className="text-2xl font-semibold">PayHub vận hành</h1>
        <p className="mt-1 text-muted">
          {expired ? "Phiên trước đã hết hạn. Đăng nhập lại để tiếp tục." : "Dành cho nhân viên PayHub."}
        </p>
        <StaffLoginForm />
      </div>
    </main>
  );
}
