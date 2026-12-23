import type { Metadata } from "next";
import Link from "next/link";

import { LoginForm } from "./login-form";

export const metadata: Metadata = { title: "Đăng nhập" };

export default async function LoginPage({ searchParams }: { searchParams: Promise<{ expired?: string; reset?: string }> }) {
  const { expired, reset } = await searchParams;
  return (
    <>
      <h1 className="text-2xl font-semibold">Đăng nhập</h1>
      {expired && <p className="mt-2 text-muted">Phiên trước đã hết hạn. Đăng nhập lại để tiếp tục.</p>}
      {reset && <p className="mt-2 text-muted">Đã đổi mật khẩu. Đăng nhập bằng mật khẩu mới.</p>}
      <LoginForm />
      <Link href="/forgot-password" className="mt-4 inline-flex min-h-11 items-center font-medium text-note underline underline-offset-4">
        Quên mật khẩu
      </Link>
      <p className="mt-2 text-muted">
        Chưa có ví?{" "}
        <Link href="/register" className="font-medium text-note underline underline-offset-4">
          Mở ví mới
        </Link>
      </p>
    </>
  );
}
