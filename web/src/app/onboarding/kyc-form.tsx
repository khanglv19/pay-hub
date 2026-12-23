"use client";

import { useActionState, useState } from "react";

import { Button, ErrorText, Field } from "@/components/ui";
import { submitKyc } from "@/lib/actions";

export function KycForm({ fullName }: { fullName: string }) {
  const [state, action, pending] = useActionState(submitKyc, undefined);
  const [values, setValues] = useState({ fullName, dateOfBirth: "", idNumber: "" });
  const bind = (name: keyof typeof values) => ({
    name,
    value: values[name],
    onChange: (event: React.ChangeEvent<HTMLInputElement>) => setValues({ ...values, [name]: event.target.value }),
  });
  return (
    <form action={action} className="mt-6 space-y-4">
      <Field label="Họ và tên trên giấy tờ" required {...bind("fullName")} />
      <Field label="Ngày sinh" type="date" required {...bind("dateOfBirth")} />
      <Field label="Số giấy tờ (12 chữ số)" inputMode="numeric" pattern="\d{12}" title="12 chữ số" required {...bind("idNumber")} />
      <ErrorText>{state?.error}</ErrorText>
      <Button disabled={pending}>{pending ? "Đang đối chiếu…" : "Xác minh"}</Button>
    </form>
  );
}
