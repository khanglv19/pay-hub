import type { Metadata } from "next";

import { load } from "@/lib/api";
import { formatMoney } from "@/lib/format";
import { TYPE_LABEL } from "@/lib/transaction";
import type { FeeRule, Limits } from "@/lib/types";

export const metadata: Metadata = { title: "Hạn mức và phí" };

export default async function LimitsPage() {
  const [limits, fees] = await Promise.all([load<Limits>("/limits"), load<FeeRule[]>("/fees")]);
  const sections = [
    {
      title: "Hạn mức",
      rows: [
        ["Chuyển và trả tiền mỗi tháng", formatMoney(limits.monthlyLimit)],
        ["Đã dùng tháng này", formatMoney(limits.monthlyUsed)],
        ["Chuyển mỗi lần, tối thiểu", formatMoney(limits.transferMin)],
        ["Nạp, rút mỗi lần", `${formatMoney(limits.bankMin)} đến ${formatMoney(limits.bankMax)}`],
      ],
    },
    {
      title: "Khi nào cần thêm mã OTP và khuôn mặt",
      rows: [
        ["Chuyển hoặc rút một lần trên", formatMoney(limits.stepUpSingle)],
        ["Tổng chuyển và rút trong ngày trên", formatMoney(limits.stepUpDaily)],
        ["Tổng hôm nay, từ lần xác thực gần nhất", formatMoney(limits.movedToday)],
        ["Trên thiết bị mới, từ", formatMoney(limits.stepUpNewDevice)],
      ],
    },
    {
      title: "Phí",
      rows: fees.map((fee) => [
        fee.type === "QR_PAYMENT" ? "Nhận tiền qua QR (cửa hàng trả)" : TYPE_LABEL[fee.type],
        [fee.rateBps > 0 && `${fee.rateBps / 100}%`, fee.fixedFee > 0 && formatMoney(fee.fixedFee)]
          .filter(Boolean)
          .join(" + ") || "Miễn phí",
      ]),
    },
  ];
  return (
    <div className="max-w-md space-y-8">
      <h1 className="text-2xl font-semibold">Hạn mức và phí</h1>
      {sections.map(({ title, rows }) => (
        <section key={title}>
          <h2 className="font-semibold">{title}</h2>
          <dl className="mt-2 divide-y divide-line border-y border-line">
            {rows.map(([name, value]) => (
              <div key={name} className="flex justify-between gap-6 py-3">
                <dt className="text-muted">{name}</dt>
                <dd className="shrink-0 font-medium tabular-nums">{value}</dd>
              </div>
            ))}
          </dl>
        </section>
      ))}
    </div>
  );
}
