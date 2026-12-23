import type { ResponseCookie } from "next/dist/compiled/@edge-runtime/cookies";

export const ACCESS_COOKIE = "ph_at";
export const REFRESH_COOKIE = "ph_rt";
/** Phiên của nhân viên, tách hẳn phiên của khách nên có thể mở cả hai cùng lúc. */
export const STAFF_COOKIE = "ph_staff";
export const BACKEND_URL = process.env.PAYHUB_BACKEND_URL ?? "http://localhost:8080";

export type Tokens = { accessToken: string; expiresInSeconds: number; refreshToken: string };

type SessionCookie = { name: string; value: string; options: Partial<ResponseCookie> };

const REFRESH_TTL_SECONDS = 7 * 24 * 60 * 60;

/** Token chỉ nằm trong cookie httpOnly: JavaScript trên trang không đọc được. */
export function sessionCookies(tokens: Tokens): SessionCookie[] {
  const base = {
    httpOnly: true,
    sameSite: "lax",
    secure: process.env.PAYHUB_COOKIE_SECURE === "true",
    path: "/",
  } as const;
  return [
    // Cookie biến mất trước khi token hết hạn 30 giây để proxy kịp đổi token mới.
    { name: ACCESS_COOKIE, value: tokens.accessToken, options: { ...base, maxAge: tokens.expiresInSeconds - 30 } },
    { name: REFRESH_COOKIE, value: tokens.refreshToken, options: { ...base, maxAge: REFRESH_TTL_SECONDS } },
  ];
}
