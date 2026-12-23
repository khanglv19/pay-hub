import type { Metadata } from "next";
import { redirect } from "next/navigation";

import { BankMoneyForm } from "@/components/bank-money-form";
import { load } from "@/lib/api";
import type { LinkedAccount, Wallet } from "@/lib/types";

export const metadata: Metadata = { title: "Nạp tiền" };

export default async function TopUpPage() {
  const [wallet, account] = await Promise.all([
    load<Wallet>("/wallet"),
    load<LinkedAccount | undefined>("/linked-account"),
  ]);
  if (!account) redirect("/bank");
  return (
    <div className="max-w-md">
      <BankMoneyForm kind="topups" balance={wallet.balance} account={account} fixedFee={0} rateBps={0} />
    </div>
  );
}
