import { ArrowDownLeft, ArrowUpRight } from "lucide-react";
import Link from "next/link";

import { dayLabel, formatMoney, formatTime } from "@/lib/format";
import { STATUS_LABEL, TYPE_LABEL } from "@/lib/transaction";
import type { Transaction } from "@/lib/types";

export function TransactionList({ items }: { items: Transaction[] }) {
  const days = Map.groupBy(items, (item) => dayLabel(item.createdAt));
  return (
    <div className="space-y-5">
      {[...days].map(([label, transactions]) => (
        <section key={label}>
          <h3 className="mb-1 text-sm text-muted">{label}</h3>
          <ul className="divide-y divide-line">
            {transactions.map((transaction) => (
              <Row key={transaction.reference} transaction={transaction} />
            ))}
          </ul>
        </section>
      ))}
    </div>
  );
}

function Row({ transaction }: { transaction: Transaction }) {
  const incoming = transaction.direction === "IN";
  const succeeded = transaction.status === "SUCCEEDED";
  const amountColor =
    transaction.status === "FAILED" ? "text-muted line-through" : incoming && succeeded ? "text-in" : "";
  const Icon = incoming ? ArrowDownLeft : ArrowUpRight;
  return (
    <li>
      <Link href={`/transactions/${transaction.reference}`} className="flex min-h-16 items-center gap-3 py-2.5">
        <Icon aria-hidden className={`size-5 shrink-0 ${incoming ? "text-in" : "text-muted"}`} />
        <span className="min-w-0 flex-1">
          <span className="block truncate font-medium">{transaction.counterpartyName}</span>
          <span className="block truncate text-sm text-muted">
            {formatTime(transaction.createdAt)}
            {transaction.type !== "TRANSFER" && `, ${TYPE_LABEL[transaction.type].toLowerCase()}`}
            {transaction.note && `, ${transaction.note}`}
            {!succeeded && `, ${STATUS_LABEL[transaction.status].toLowerCase()}`}
          </span>
        </span>
        <span className={`shrink-0 font-semibold tabular-nums ${amountColor}`}>
          <span className="sr-only">{incoming ? "Tiền vào " : "Tiền ra "}</span>
          {incoming ? "+" : "−"}
          {formatMoney(transaction.amount)}
        </span>
      </Link>
    </li>
  );
}
