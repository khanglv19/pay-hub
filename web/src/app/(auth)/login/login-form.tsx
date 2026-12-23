"use client";

import { useActionState, useState } from "react";

import { Button, ErrorText, Field } from "@/components/ui";
import { login } from "@/lib/actions";

export function LoginForm() {
  const [state, action, pending] = useActionState(login, undefined);
  const [phone, setPhone] = useState("");
  return (
    <form action={action} className="mt-6 space-y-4">
      <Field
        label="Số điện thoại"
        name="phone"
        type="tel"
        autoComplete="tel"
        required
        value={phone}
        onChange={(event) => setPhone(event.target.value)}
      />
      <Field label="Mật khẩu" name="password" type="password" autoComplete="current-password" required />
      <ErrorText>{state?.error}</ErrorText>
      <Button disabled={pending}>{pending ? "Đang đăng nhập…" : "Đăng nhập"}</Button>
    </form>
  );
}
