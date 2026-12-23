import type { Metadata } from "next";
import Link from "next/link";

import { ActionForm } from "@/components/admin/action-form";
import { Badge } from "@/components/admin/badge";
import { answerDispute } from "@/lib/admin-actions";
import type { Staff, StaffDispute } from "@/lib/admin-types";
import { staffLoad } from "@/lib/api";
import { formatDay, formatTime } from "@/lib/format";

export const metadata: Metadata = { title: "Khiếu nại" };

export default async function DisputesPage() {
  const [me, disputes] = await Promise.all([staffLoad<Staff>("/me"), staffLoad<StaffDispute[]>("/disputes")]);
  return (
    <>
      <h1 className="text-2xl font-semibold">Khiếu nại</h1>
      <div className="mt-5 max-w-3xl space-y-4">
        {disputes.length === 0 && <p className="rounded-xl bg-white p-6 text-muted">Chưa có khách nào báo sự cố.</p>}
        {disputes.map((dispute) => (
          <article key={dispute.id} className="rounded-xl bg-white p-5">
            <div className="flex flex-wrap items-center gap-x-4 gap-y-1 text-sm">
              <Badge tone={dispute.status === "OPEN" ? "waiting" : "good"}>
                {dispute.status === "OPEN" ? "Chờ trả lời" : "Đã trả lời"}
              </Badge>
              <Link href={`/admin/transactions/${dispute.transactionRef}`} className="font-medium text-note underline underline-offset-4">
                {dispute.transactionRef}
              </Link>
              <Link href={`/admin/customers/${dispute.userId}`} className="text-note underline underline-offset-4">
                Xem khách
              </Link>
              <span className="text-muted">
                {formatDay(dispute.createdAt)} {formatTime(dispute.createdAt)}
              </span>
            </div>
            <p className="mt-3 break-words">{dispute.message}</p>
            {dispute.answer && (
              <p className="mt-3 border-t border-line pt-3 break-words">
                <span className="block text-sm text-muted">{dispute.answeredBy} trả lời</span>
                {dispute.answer}
              </p>
            )}
            {dispute.status === "OPEN" && me.role !== "ADMIN" && (
              <ActionForm
                action={answerDispute.bind(null, dispute.id)}
                buttons={[{ label: "Gửi trả lời" }]}
                className="mt-4 space-y-3"
              >
                <label className="block">
                  <span className="mb-1.5 block text-sm font-medium">Trả lời, khách nhận qua email</span>
                  <textarea name="answer" required rows={3} maxLength={1000} className="w-full rounded-xl border border-line bg-white p-3" />
                </label>
              </ActionForm>
            )}
          </article>
        ))}
      </div>
    </>
  );
}
