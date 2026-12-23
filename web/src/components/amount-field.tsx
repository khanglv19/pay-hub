"use client";

import { formatNumber } from "@/lib/format";

import { Field } from "./ui";

/** Nút chọn nhanh mang màu của đúng tờ tiền đó. */
const NOTES = [
  { value: 50_000, color: "#a3476b" },
  { value: 100_000, color: "#3f6f3a" },
  { value: 200_000, color: "#96472f" },
  { value: 500_000, color: "#0a5566" },
];

export function AmountField({
  value,
  onChange,
  hint,
}: {
  value: number;
  onChange: (value: number) => void;
  hint: string;
}) {
  return (
    <div>
      <Field
        label="Số tiền"
        name="amount"
        inputMode="numeric"
        autoComplete="off"
        required
        placeholder="0"
        hint={hint}
        value={value ? formatNumber(value) : ""}
        onChange={(event) => onChange(Number(event.target.value.replace(/\D/g, "").slice(0, 12)))}
      />
      <div className="mt-3 grid grid-cols-4 gap-2">
        {NOTES.map((note) => (
          <button
            key={note.value}
            type="button"
            onClick={() => onChange(note.value)}
            aria-pressed={value === note.value}
            style={{ backgroundColor: note.color }}
            className="min-h-11 rounded-md text-sm font-semibold text-white tabular-nums ring-ink ring-offset-2 ring-offset-paper aria-pressed:ring-2"
          >
            {formatNumber(note.value)}
          </button>
        ))}
      </div>
    </div>
  );
}
