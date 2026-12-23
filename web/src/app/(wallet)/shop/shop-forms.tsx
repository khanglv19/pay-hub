"use client";

import { useActionState, useState, useTransition } from "react";

import { AmountField } from "@/components/amount-field";
import { Button, ErrorText, Field } from "@/components/ui";
import { createQrCode, openShop } from "@/lib/actions";

export function OpenShopForm() {
  const [state, action, pending] = useActionState(openShop, undefined);
  const [name, setName] = useState("");
  return (
    <form action={action} className="mt-6 space-y-5">
      <Field label="Tên cửa hàng" name="shopName" maxLength={60} required value={name} onChange={(event) => setName(event.target.value)} />
      <ErrorText>{state?.error}</ErrorText>
      <Button disabled={pending}>Mở cửa hàng</Button>
    </form>
  );
}

export function NewQrForm({ fee }: { fee: string }) {
  const [amount, setAmount] = useState(0);
  const [description, setDescription] = useState("");
  const [error, setError] = useState<string>();
  const [pending, startTransition] = useTransition();
  return (
    <form
      className="mt-5 space-y-5"
      onSubmit={(event) => {
        event.preventDefault();
        startTransition(async () => setError((await createQrCode(amount, description))?.message));
      }}
    >
      <AmountField value={amount} onChange={setAmount} hint={fee ? `Phí ${fee} trừ vào tiền bạn nhận.` : "Miễn phí."} />
      <Field
        label="Nội dung (không bắt buộc)"
        name="description"
        maxLength={100}
        value={description}
        onChange={(event) => setDescription(event.target.value)}
      />
      <ErrorText>{pending ? undefined : error}</ErrorText>
      <Button disabled={pending}>Tạo mã QR</Button>
    </form>
  );
}
