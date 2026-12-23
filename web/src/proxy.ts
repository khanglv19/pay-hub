import { NextResponse, type NextRequest } from "next/server";

import { ACCESS_COOKIE, BACKEND_URL, REFRESH_COOKIE, STAFF_COOKIE, sessionCookies, type Tokens } from "@/lib/session";

const PUBLIC_PATHS = ["/login", "/register", "/verify", "/forgot-password"];

/** Đổi access token đã hết hạn trước khi trang chạy, vì Server Component không ghi được cookie. */
export async function proxy(request: NextRequest) {
  const { pathname } = request.nextUrl;
  if (pathname === "/admin" || pathname.startsWith("/admin/")) {
    const allowed = pathname === "/admin/login" || request.cookies.has(STAFF_COOKIE);
    return allowed ? NextResponse.next() : NextResponse.redirect(new URL("/admin/login", request.url));
  }
  if (PUBLIC_PATHS.includes(pathname) || request.cookies.has(ACCESS_COOKIE)) {
    return NextResponse.next();
  }
  const refreshToken = request.cookies.get(REFRESH_COOKIE)?.value;
  if (!refreshToken) {
    return NextResponse.redirect(new URL("/login", request.url));
  }

  let refreshed: Response;
  try {
    refreshed = await fetch(`${BACKEND_URL}/api/v1/auth/refresh`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ refreshToken }),
    });
  } catch {
    // Backend tạm mất kết nối: giữ phiên, để trang tự báo lỗi.
    return NextResponse.next();
  }
  if (refreshed.status === 401) {
    const response = NextResponse.redirect(new URL("/login?expired=1", request.url));
    response.cookies.delete(REFRESH_COOKIE);
    return response;
  }
  if (!refreshed.ok) {
    return NextResponse.next();
  }

  const cookies = sessionCookies((await refreshed.json()) as Tokens);
  cookies.forEach(({ name, value }) => request.cookies.set(name, value));
  const response = NextResponse.next({ request: { headers: request.headers } });
  cookies.forEach(({ name, value, options }) => response.cookies.set(name, value, options));
  return response;
}

export const config = {
  matcher: ["/((?!_next/|favicon.ico|icon).*)"],
};
