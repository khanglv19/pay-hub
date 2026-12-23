"use client";

import { Button } from "@/components/ui";

export default function ErrorPage({ retry }: { error: unknown; retry: () => void }) {
  return (
    <main className="mx-auto flex min-h-dvh max-w-sm flex-col justify-center gap-4 px-5">
      <h1 className="text-2xl font-semibold">Không tải được dữ liệu</h1>
      <p className="text-muted">PayHub chưa trả lời. Tiền của bạn không bị ảnh hưởng, hãy thử tải lại.</p>
      <Button onClick={() => retry()}>Tải lại</Button>
    </main>
  );
}
