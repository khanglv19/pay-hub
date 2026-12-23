"use client";

/** Một ô nhập thật nằm trên sáu ô vẽ, nhờ vậy dán mã, xóa và trình đọc màn hình đều hoạt động bình thường. */
export function PinInput({
  label,
  value,
  onChange,
  onComplete,
  masked = true,
  busy = false,
  autoFocus = false,
}: {
  label: string;
  value: string;
  onChange: (value: string) => void;
  onComplete?: (value: string) => void;
  masked?: boolean;
  /** Không dùng disabled: ô bị disabled sẽ mất con trỏ và người dùng phải bấm lại mới gõ tiếp được. */
  busy?: boolean;
  autoFocus?: boolean;
}) {
  return (
    <label className="block">
      <span className="mb-1.5 block text-sm font-medium">{label}</span>
      <span className="group relative grid grid-cols-6 gap-2">
        <input
          type={masked ? "password" : "text"}
          inputMode="numeric"
          autoComplete={masked ? "off" : "one-time-code"}
          maxLength={6}
          value={value}
          readOnly={busy}
          autoFocus={autoFocus}
          onChange={(event) => {
            const digits = event.target.value.replace(/\D/g, "").slice(0, 6);
            onChange(digits);
            if (digits.length === 6 && digits !== value) onComplete?.(digits);
          }}
          className="absolute inset-0 z-10 w-full cursor-text opacity-0"
        />
        {Array.from({ length: 6 }, (_, i) => (
          <span
            key={i}
            aria-hidden
            className={`grid h-14 place-items-center rounded-xl border bg-white text-xl font-semibold tabular-nums ${
              i === Math.min(value.length, 5)
                ? "border-line group-focus-within:border-lotus group-focus-within:ring-2 group-focus-within:ring-lotus/30"
                : "border-line"
            }`}
          >
            {value[i] && (masked ? <span className="size-3 rounded-full bg-ink" /> : value[i])}
          </span>
        ))}
      </span>
    </label>
  );
}
