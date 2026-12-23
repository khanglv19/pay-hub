import type { Metadata } from "next";

import { BankLinkSection } from "@/components/bank-link-section";

export const metadata: Metadata = { title: "Liên kết ngân hàng" };

export default function BankPage() {
  return (
    <div className="max-w-md">
      <h1 className="text-2xl font-semibold">Liên kết ngân hàng</h1>
      <p className="mt-2 mb-6 text-muted">
        Mỗi ví dùng một tài khoản ngân hàng đứng tên bạn. Liên kết mới sẽ thay liên kết cũ.
      </p>
      <BankLinkSection />
    </div>
  );
}
