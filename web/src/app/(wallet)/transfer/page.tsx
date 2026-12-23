import type { Metadata } from "next";

import { load } from "@/lib/api";
import type { Wallet } from "@/lib/types";

import { TransferForm } from "./transfer-form";

export const metadata: Metadata = { title: "Chuyển tiền" };

export default async function TransferPage() {
  const wallet = await load<Wallet>("/wallet");
  return (
    <div className="max-w-md">
      <TransferForm balance={wallet.balance} />
    </div>
  );
}
