import type { Metadata } from "next";
import Link from "next/link";

import { Table } from "@/components/admin/table";
import type { AuditEntry } from "@/lib/admin-types";
import { staffLoad } from "@/lib/api";
import { formatDay, formatTime } from "@/lib/format";

export const metadata: Metadata = { title: "Nhật ký" };

const PAGE_SIZE = 50;
const ACTION: Record<string, string> = {
  CREATE_ADJUSTMENT: "Lập phiếu điều chỉnh",
  APPROVE_ADJUSTMENT: "Duyệt phiếu điều chỉnh",
  REJECT_ADJUSTMENT: "Từ chối phiếu điều chỉnh",
  ANSWER_DISPUTE: "Trả lời khiếu nại",
  LOCK_WALLET: "Khóa ví",
  UNLOCK_WALLET: "Mở khóa ví",
  RECONCILE: "Chạy đối soát",
  RESOLVE_MISMATCH: "Xử lý sai lệch",
  CHANGE_FEE: "Đổi biểu phí",
  CREATE_STAFF: "Thêm nhân viên",
  LOCK_STAFF: "Khóa nhân viên",
  UNLOCK_STAFF: "Mở khóa nhân viên",
};

export default async function AuditPage({ searchParams }: { searchParams: Promise<{ before?: string }> }) {
  const { before } = await searchParams;
  const entries = await staffLoad<AuditEntry[]>(`/audit-logs${before ? `?before=${encodeURIComponent(before)}` : ""}`);
  return (
    <>
      <h1 className="text-2xl font-semibold">Nhật ký thao tác</h1>
      <p className="mt-1 mb-5 text-muted">Ghi tự động, không ai sửa hay xóa được từ ứng dụng.</p>
      <Table
        empty="Chưa có thao tác nào."
        columns={[{ label: "Thời gian" }, { label: "Nhân viên" }, { label: "Việc" }, { label: "Đối tượng" }, { label: "Chi tiết" }]}
        rows={entries.map((entry) => ({
          key: entry.id,
          cells: [
            <span key="time" className="whitespace-nowrap tabular-nums">
              {formatDay(entry.createdAt)} {formatTime(entry.createdAt)}
            </span>,
            entry.staffName,
            ACTION[entry.action] ?? entry.action,
            entry.target,
            entry.detail,
          ],
        }))}
      />
      {entries.length === PAGE_SIZE && (
        <Link
          href={`/admin/audit?before=${entries[PAGE_SIZE - 1].id}`}
          className="mt-4 inline-flex min-h-11 items-center font-medium text-note underline underline-offset-4"
        >
          Xem cũ hơn
        </Link>
      )}
    </>
  );
}
