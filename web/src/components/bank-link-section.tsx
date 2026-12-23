import { api } from "@/lib/api";
import type { Bank } from "@/lib/types";

import { BankLinkForm } from "./bank-link-form";

const CONSOLE_URL = process.env.PAYHUB_BANK_CONSOLE_URL ?? "http://localhost:8090";

export async function BankLinkSection() {
  const banks = await api<Bank[]>("GET", "/banks");
  if (!banks.ok) return <p>{banks.message}</p>;
  return (
    <>
      <BankLinkForm banks={banks.data} />
      <p className="mt-6 text-sm text-muted">
        Đây là ngân hàng giả lập.{" "}
        <a href={CONSOLE_URL} target="_blank" rel="noreferrer" className="font-medium text-note underline underline-offset-4">
          Mở một tài khoản ngân hàng
        </a>{" "}
        nếu bạn chưa có, rồi quay lại đây nhập số tài khoản.
      </p>
    </>
  );
}
