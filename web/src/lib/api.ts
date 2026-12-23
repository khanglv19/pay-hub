import "server-only";

import { cookies } from "next/headers";
import { redirect } from "next/navigation";

import { ACCESS_COOKIE, BACKEND_URL, STAFF_COOKIE } from "./session";

export type Failure = { ok: false; code: string; message: string };
export type Result<T> = { ok: true; data: T } | Failure;

type Session = { cookie: string; login: string };
type Options = { body?: unknown; headers?: Record<string, string>; anonymous?: boolean; session?: Session };

const CUSTOMER: Session = { cookie: ACCESS_COOKIE, login: "/login?expired=1" };
const STAFF: Session = { cookie: STAFF_COOKIE, login: "/admin/login?expired=1" };

const UNAVAILABLE: Failure = {
  ok: false,
  code: "UNAVAILABLE",
  message: "Không kết nối được tới PayHub. Kiểm tra mạng rồi thử lại.",
};

type Method = "GET" | "POST" | "PUT";

export async function api<T = void>(method: Method, path: string, options: Options = {}): Promise<Result<T>> {
  const session = options.session ?? CUSTOMER;
  const headers: Record<string, string> = { ...options.headers };
  if (options.body !== undefined) {
    headers["Content-Type"] = "application/json";
  }
  if (!options.anonymous) {
    const token = (await cookies()).get(session.cookie)?.value;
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
    redirect(session.login);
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
  return dataOf(path, await api<T>("GET", path));
}

export const staffApi = <T = void>(method: Method, path: string, body?: unknown) =>
  api<T>(method, `/admin${path}`, { body, session: STAFF });

export async function staffLoad<T>(path: string): Promise<T> {
  return dataOf(path, await staffApi<T>("GET", path));
}

function dataOf<T>(path: string, result: Result<T>): T {
  if (!result.ok) {
    throw new Error(`${path}: ${result.code}`);
  }
  return result.data;
}
