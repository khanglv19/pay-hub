import "server-only";

import { headers } from "next/headers";

/** Địa chỉ mà trình duyệt đang dùng để vào PayHub. */
export async function requestOrigin(): Promise<string> {
  const incoming = await headers();
  const protocol = incoming.get("x-forwarded-proto") ?? "http";
  return `${protocol}://${incoming.get("x-forwarded-host") ?? incoming.get("host")}`;
}
