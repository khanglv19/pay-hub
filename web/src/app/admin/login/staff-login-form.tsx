"use client";

import { useActionState, useState } from "react";

import { Button, ErrorText, Field } from "@/components/ui";
import { staffLogin } from "@/lib/admin-actions";

export function StaffLoginForm() {
  const [state, action, pending] = useActionState(staffLogin, undefined);
  const [username, setUsername] = useState("");
  return (
    <form action={action} className="mt-6 space-y-4">
      <Field
        label="Tên đăng nhập"
        name="username"
        autoComplete="username"
        autoCapitalize="none"
        required
        value={username}
        onChange={(event) => setUsername(event.target.value)}
      />
      <Field label="Mật khẩu" name="password" type="password" autoComplete="current-password" required />
      <ErrorText>{state?.error}</ErrorText>
      <Button disabled={pending}>{pending ? "Đang đăng nhập…" : "Đăng nhập"}</Button>
    </form>
  );
}
