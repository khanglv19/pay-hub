import Link from "next/link";

import type { TransactionRecord } from "@/lib/admin-types";
import { formatDay, formatMoney, formatTime } from "@/lib/format";
import { STATUS_LABEL, TYPE_LABEL } from "@/lib/transaction";

import { Badge } from "./badge";
import { Table } from "./table";

const TONE = { PROCESSING: "waiting", SUCCEEDED: "good", FAILED: "bad", NEEDS_REVIEW: "waiting" } as const;

export function TransactionStatus({ status }: { status: TransactionRecord["status"] }) {
  return <Badge tone={TONE[status]}>{STATUS_LABEL[status]}</Badge>;
}

export function TransactionsTable({ items, empty }: { items: TransactionRecord[]; empty: string }) {
  return (
    <Table
      empty={empty}
      columns={[
        { label: "Mã" },
        { label: "Thời gian" },
        { label: "Loại" },
        { label: "Từ" },
        { label: "Đến" },
        { label: "Số tiền", numeric: true },
        { label: "Phí", numeric: true },
        { label: "Trạng thái" },
      ]}
      rows={items.map((item) => ({
        key: item.id,
        cells: [
          <Link key="ref" href={`/admin/transactions/${item.reference}`} className="font-medium whitespace-nowrap text-note underline underline-offset-4">
            {item.reference}
          </Link>,
          <span key="time" className="tabular-nums">
            {formatDay(item.createdAt)} {formatTime(item.createdAt)}
          </span>,
          <span key="type" className="whitespace-nowrap">{TYPE_LABEL[item.type]}</span>,
          <Party key="from" name={item.senderName} account={item.senderAccount} />,
          <Party key="to" name={item.receiverName} account={item.receiverAccount} />,
          formatMoney(item.amount),
          item.fee > 0 ? formatMoney(item.fee) : "0đ",
          <TransactionStatus key="status" status={item.status} />,
        ],
      }))}
    />
  );
}

function Party({ name, account }: { name: string; account: string }) {
  return (
    <>
      <span className="block">{name}</span>
      {account !== name && <span className="block text-muted tabular-nums">{account}</span>}
    </>
  );
}
