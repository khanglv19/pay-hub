import "server-only";

import { randomUUID } from "node:crypto";

import { cookies } from "next/headers";

const DEVICE_COOKIE = "ph_device";
const ONE_YEAR_SECONDS = 365 * 24 * 60 * 60;

/** Mã của trình duyệt này. Backend dựa vào nó để nhận ra thiết bị lạ. Chỉ gọi trong server action vì có thể ghi cookie. */
export async function deviceHeader(): Promise<Record<string, string>> {
  const store = await cookies();
  let device = store.get(DEVICE_COOKIE)?.value;
  if (!device) {
    device = randomUUID();
    store.set(DEVICE_COOKIE, device, {
      httpOnly: true,
      sameSite: "lax",
      secure: process.env.PAYHUB_COOKIE_SECURE === "true",
      path: "/",
      maxAge: ONE_YEAR_SECONDS,
    });
  }
  return { "X-Device-Id": device };
}
