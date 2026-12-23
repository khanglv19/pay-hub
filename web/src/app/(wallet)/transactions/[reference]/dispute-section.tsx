"use client";

import { useState, useTransition } from "react";

import { Button, ErrorText, TextButton } from "@/components/ui";
import { openDispute } from "@/lib/actions";
import { formatDay } from "@/lib/format";
import type { Dispute } from "@/lib/types";

export function DisputeSection({ reference, disputes }: { reference: string; disputes: Dispute[] }) {
  const [writing, setWriting] = useState(false);
  const [message, setMessage] = useState("");
  const [error, setError] = useState<string>();
  const [pending, startTransition] = useTransition();

  const send = () =>
    startTransition(async () => {
      const failure = await openDispute(reference, message);
      setError(failure?.message);
      if (!failure) {
        setWriting(false);
        setMessage("");
      }
    });

  return (
    <section className="mt-4 space-y-4">
      {disputes.map((dispute) => (
        <article key={dispute.createdAt} className="rounded-2xl border border-line bg-white p-4">
          <p className="text-sm text-muted">Bạn đã báo ngày {formatDay(dispute.createdAt)}</p>
          <p className="mt-1 break-words">{dispute.message}</p>
          <p className="mt-3 text-sm text-muted">{dispute.answer ? "PayHub trả lời" : "PayHub đang kiểm tra"}</p>
          {dispute.answer && <p className="mt-1 font-medium break-words">{dispute.answer}</p>}
        </article>
      ))}
      {writing ? (
        <form
          className="space-y-3"
          onSubmit={(event) => {
            event.preventDefault();
            send();
          }}
        >
          <label className="block">
            <span className="mb-1.5 block text-sm font-medium">Chuyện gì đã xảy ra?</span>
            <textarea
              required
              autoFocus
              rows={4}
              maxLength={1000}
              value={message}
              onChange={(event) => setMessage(event.target.value)}
              className="w-full rounded-xl border border-line bg-white p-4"
            />
          </label>
          <ErrorText>{pending ? undefined : error}</ErrorText>
          <Button disabled={pending}>{pending ? "Đang gửi…" : "Gửi cho PayHub"}</Button>
          <TextButton onClick={() => setWriting(false)} disabled={pending}>
            Hủy
          </TextButton>
        </form>
      ) : (
        disputes.every((dispute) => dispute.status !== "OPEN") && (
          <TextButton onClick={() => setWriting(true)}>Báo sự cố về giao dịch này</TextButton>
        )
      )}
    </section>
  );
}
