import type { Metadata } from "next";

import { load } from "@/lib/api";
import type { FeeRule, Wallet } from "@/lib/types";

import { TransferForm } from "./transfer-form";

export const metadata: Metadata = { title: "Chuyển tiền" };

export default async function TransferPage() {
  const [wallet, fees] = await Promise.all([load<Wallet>("/wallet"), load<FeeRule[]>("/fees")]);
  const rule = fees.find((fee) => fee.type === "TRANSFER");
  return (
    <div className="max-w-md">
      <TransferForm balance={wallet.balance} fixedFee={rule?.fixedFee ?? 0} rateBps={rule?.rateBps ?? 0} />
    </div>
  );
}
