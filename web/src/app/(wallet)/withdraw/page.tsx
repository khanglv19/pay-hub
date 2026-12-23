import type { Metadata } from "next";
import { redirect } from "next/navigation";

import { BankMoneyForm } from "@/components/bank-money-form";
import { load } from "@/lib/api";
import type { FeeRule, LinkedAccount, Wallet } from "@/lib/types";

export const metadata: Metadata = { title: "Rút tiền" };

export default async function WithdrawPage() {
  const [wallet, account, fees] = await Promise.all([
    load<Wallet>("/wallet"),
    load<LinkedAccount | undefined>("/linked-account"),
    load<FeeRule[]>("/fees"),
  ]);
  if (!account) redirect("/bank");
  const rule = fees.find((fee) => fee.type === "WITHDRAWAL");
  return (
    <div className="max-w-md">
      <BankMoneyForm
        kind="withdrawals"
        balance={wallet.balance}
        account={account}
        fixedFee={rule?.fixedFee ?? 0}
        rateBps={rule?.rateBps ?? 0}
      />
    </div>
  );
}
