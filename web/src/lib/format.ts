const VIETNAM = "Asia/Ho_Chi_Minh";
const number = new Intl.NumberFormat("vi-VN");
const time = new Intl.DateTimeFormat("vi-VN", { timeZone: VIETNAM, hour: "2-digit", minute: "2-digit" });
const day = new Intl.DateTimeFormat("vi-VN", { timeZone: VIETNAM, day: "2-digit", month: "2-digit", year: "numeric" });

export const formatNumber = (value: number) => number.format(value);
export const formatMoney = (value: number) => `${number.format(value)}đ`;
export const formatTime = (iso: string) => time.format(new Date(iso));
export const formatDay = (iso: string) => day.format(new Date(iso));

export function dayLabel(iso: string): string {
  const label = formatDay(iso);
  const now = Date.now();
  if (label === day.format(now)) return "Hôm nay";
  if (label === day.format(now - 24 * 60 * 60 * 1000)) return "Hôm qua";
  return label;
}

/** Ngày không có giờ, dạng 2026-12-23. */
export const formatPlainDay = (date: string) => date.split("-").reverse().join("/");

/** Ngày theo giờ Việt Nam, dạng 2026-12-23. */
export const vietnamDate = (offsetDays = 0) =>
  new Intl.DateTimeFormat("sv-SE", { timeZone: VIETNAM }).format(Date.now() + offsetDays * 24 * 60 * 60 * 1000);
