"use client";

import { useState } from "react";

import type { DayTotal } from "@/lib/admin-types";
import { formatMoney, formatNumber } from "@/lib/format";

const HEIGHT = 160;
const shortDay = (day: string) => day.split("-").reverse().slice(0, 2).join("/");

/** Một dãy số liệu nên không cần chú giải; rê chuột, chạm hay dùng phím Tab để xem từng ngày. */
export function VolumeChart({ days }: { days: DayTotal[] }) {
  const [active, setActive] = useState(days.length - 1);
  const max = Math.max(...days.map((day) => day.amount), 1);
  const shown = days[active];
  return (
    <figure className="rounded-xl bg-white p-5">
      <figcaption className="flex flex-wrap items-baseline justify-between gap-x-6 gap-y-1">
        <span className="font-semibold">Tiền luân chuyển 14 ngày qua</span>
        <span aria-live="polite" className="text-sm tabular-nums">
          {shortDay(shown.day)}: {formatMoney(shown.amount)}, {formatNumber(shown.count)} giao dịch
        </span>
      </figcaption>
      <div className="mt-5 flex items-end border-b border-line" style={{ height: HEIGHT }}>
        {days.map((day, i) => (
          <button
            key={day.day}
            type="button"
            onMouseEnter={() => setActive(i)}
            onFocus={() => setActive(i)}
            onClick={() => setActive(i)}
            aria-label={`${shortDay(day.day)}: ${formatMoney(day.amount)}, ${day.count} giao dịch`}
            className="flex h-full flex-1 items-end justify-center px-px"
          >
            <span
              className={`w-full max-w-9 rounded-t-sm ${i === active ? "bg-note-deep" : "bg-note/55"}`}
              style={{ height: day.amount === 0 ? 0 : Math.max(2, (day.amount / max) * (HEIGHT - 8)) }}
            />
          </button>
        ))}
      </div>
      <div aria-hidden className="mt-2 flex text-center text-xs text-muted tabular-nums">
        {days.map((day, i) => (
          <span key={day.day} className={`flex-1 ${i % 2 === 0 ? "max-sm:invisible" : ""}`}>
            {shortDay(day.day)}
          </span>
        ))}
      </div>
    </figure>
  );
}
