import "server-only";

import { cookies } from "next/headers";
import { redirect } from "next/navigation";

import { ACCESS_COOKIE, BACKEND_URL } from "./session";

export type Failure = { ok: false; code: string; message: string };
export type Result<T> = { ok: true; data: T } | Failure;

type Options = { body?: unknown; headers?: Record<string, string>; anonymous?: boolean };

const UNAVAILABLE: Failure = {
  ok: false,
  code: "UNAVAILABLE",
  message: "Không kết nối được tới PayHub. Kiểm tra mạng rồi thử lại.",
};

export async function api<T = void>(method: "GET" | "POST", path: string, options: Options = {}): Promise<Result<T>> {
  const headers: Record<string, string> = { ...options.headers };
  if (options.body !== undefined) {
    headers["Content-Type"] = "application/json";
  }
  if (!options.anonymous) {
    const token = (await cookies()).get(ACCESS_COOKIE)?.value;
    if (token) headers.Authorization = `Bearer ${token}`;
  }

  let response: Response;
  let text: string;
  try {
    response = await fetch(`${BACKEND_URL}/api/v1${path}`, {
      method,
      headers,
      body: options.body === undefined ? undefined : JSON.stringify(options.body),
      cache: "no-store",
    });
    text = await response.text();
  } catch {
    return UNAVAILABLE;
  }
  if (response.status === 401 && !options.anonymous) {
    redirect("/login?expired=1");
  }
  if (response.ok) {
    return { ok: true, data: (text ? JSON.parse(text) : undefined) as T };
  }
  try {
    const problem = JSON.parse(text) as { code?: string; detail?: string };
    return {
      ok: false,
      code: problem.code ?? "UNKNOWN",
      message: problem.detail ?? "Yêu cầu không thực hiện được.",
    };
  } catch {
    return UNAVAILABLE;
  }
}

/** Dùng khi vẽ trang: không có dữ liệu thì để error.tsx hiển thị. */
export async function load<T>(path: string): Promise<T> {
  const result = await api<T>("GET", path);
  if (!result.ok) {
    throw new Error(`${path}: ${result.code}`);
  }
  return result.data;
}
