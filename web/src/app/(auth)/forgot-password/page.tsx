import type { Metadata } from "next";
import Link from "next/link";

import { ForgotPasswordForm } from "./forgot-password-form";

export const metadata: Metadata = { title: "Quên mật khẩu" };

export default function ForgotPasswordPage() {
  return (
    <>
      <h1 className="text-2xl font-semibold">Quên mật khẩu</h1>
      <ForgotPasswordForm />
      <Link href="/login" className="mt-4 inline-flex min-h-11 items-center font-medium text-note underline underline-offset-4">
        Về đăng nhập
      </Link>
    </>
  );
}
