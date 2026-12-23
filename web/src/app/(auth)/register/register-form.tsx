"use client";

import { useActionState, useState } from "react";

import { Button, ErrorText, Field } from "@/components/ui";
import { register } from "@/lib/actions";

export function RegisterForm() {
  const [state, action, pending] = useActionState(register, undefined);
  // React xóa form sau mỗi lần gửi; giữ lại để người dùng không phải nhập lại khi có lỗi.
  const [values, setValues] = useState({ phone: "", email: "", fullName: "" });
  const bind = (name: keyof typeof values) => ({
    name,
    value: values[name],
    onChange: (event: React.ChangeEvent<HTMLInputElement>) => setValues({ ...values, [name]: event.target.value }),
  });
  return (
    <form action={action} className="mt-6 space-y-4">
      <Field label="Họ và tên" autoComplete="name" required {...bind("fullName")} />
      <Field label="Số điện thoại" type="tel" autoComplete="tel" required {...bind("phone")} />
      <Field label="Email" type="email" autoComplete="email" required hint="PayHub gửi mã xác minh tới email này." {...bind("email")} />
      <Field
        label="Mật khẩu"
        name="password"
        type="password"
        autoComplete="new-password"
        required
        minLength={8}
        hint="Từ 8 ký tự, có cả chữ và số."
      />
      <ErrorText>{state?.error}</ErrorText>
      <Button disabled={pending}>{pending ? "Đang gửi mã…" : "Tiếp tục"}</Button>
    </form>
  );
}
