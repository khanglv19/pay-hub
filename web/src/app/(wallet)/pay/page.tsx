import type { Metadata } from "next";

import { Scanner } from "./scanner";

export const metadata: Metadata = { title: "Quét QR" };

export default function ScanPage() {
  return (
    <div className="max-w-md">
      <h1 className="text-2xl font-semibold">Quét mã QR để trả tiền</h1>
      <Scanner />
    </div>
  );
}
