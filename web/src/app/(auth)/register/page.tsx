import type { Metadata } from "next";
import Link from "next/link";

import { RegisterForm } from "./register-form";

export const metadata: Metadata = { title: "Mở ví" };

export default function RegisterPage() {
  return (
    <>
      <h1 className="text-2xl font-semibold">Mở ví PayHub</h1>
      <RegisterForm />
      <p className="mt-6 text-muted">
        Đã có ví?{" "}
        <Link href="/login" className="font-medium text-note underline underline-offset-4">
          Đăng nhập
        </Link>
      </p>
    </>
  );
}
