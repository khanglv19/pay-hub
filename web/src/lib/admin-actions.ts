"use server";

import { revalidatePath } from "next/cache";
import { cookies } from "next/headers";
import { redirect } from "next/navigation";

import { api, staffApi } from "./api";
import { STAFF_COOKIE } from "./session";
import type { FormState } from "./types";

const field = (form: FormData, name: string) => String(form.get(name) ?? "");
const amountOf = (form: FormData, name: string) => Number(field(form, name).replace(/\D/g, ""));

/** Làm xong một việc thì vẽ lại cả khu vận hành, vì các con số tổng quan cũng đổi theo. */
async function run(method: "POST" | "PUT", path: string, body: unknown): Promise<FormState> {
  const result = await staffApi(method, path, body);
  if (!result.ok) return { error: result.message };
  revalidatePath("/admin", "layout");
  return { done: true };
}

export async function staffLogin(_: FormState, form: FormData): Promise<FormState> {
  const result = await api<{ accessToken: string; expiresInSeconds: number }>("POST", "/admin/auth/login", {
    anonymous: true,
    body: { username: field(form, "username"), password: field(form, "password") },
  });
  if (!result.ok) return { error: result.message };
  (await cookies()).set(STAFF_COOKIE, result.data.accessToken, {
    httpOnly: true,
    sameSite: "strict",
    secure: process.env.PAYHUB_COOKIE_SECURE === "true",
    path: "/admin",
    maxAge: result.data.expiresInSeconds,
  });
  redirect("/admin");
}

export async function staffLogout() {
  (await cookies()).delete({ name: STAFF_COOKIE, path: "/admin" });
  redirect("/admin/login");
}

export async function setWalletLocked(userId: number, locked: boolean, _: FormState, form: FormData) {
  return run("POST", `/wallets/${userId}/lock`, { locked, reason: field(form, "reason") });
}

export async function answerDispute(id: number, _: FormState, form: FormData) {
  return run("POST", `/disputes/${id}/answer`, { answer: field(form, "answer") });
}

export async function reconcile(_: FormState, form: FormData) {
  return run("POST", "/reconciliations", { date: field(form, "date") });
}

export async function resolveMismatch(id: number, _: FormState, form: FormData) {
  return run("POST", `/mismatches/${id}/resolve`, { resolution: field(form, "resolution") });
}

export async function createAdjustment(_: FormState, form: FormData) {
  return run("POST", "/adjustments", {
    phone: field(form, "phone"),
    direction: field(form, "direction"),
    amount: amountOf(form, "amount"),
    counterpart: field(form, "counterpart"),
    reason: field(form, "reason"),
    mismatchId: Number(field(form, "mismatchId")) || null,
  });
}

export async function decideAdjustment(id: number, _: FormState, form: FormData) {
  return run("POST", `/adjustments/${id}/decide`, { approve: field(form, "decision") === "approve" });
}

export async function changeFee(type: string, _: FormState, form: FormData) {
  const percent = Number(field(form, "percent").replace(",", "."));
  if (!Number.isFinite(percent)) return { error: "Tỷ lệ phí không hợp lệ." };
  return run("PUT", `/fees/${type}`, { fixedFee: amountOf(form, "fixedFee"), rateBps: Math.round(percent * 100) });
}

export async function createStaff(_: FormState, form: FormData) {
  return run("POST", "/staff", {
    username: field(form, "username"),
    fullName: field(form, "fullName"),
    password: field(form, "password"),
    role: field(form, "role"),
  });
}

export async function setStaffLocked(id: number, locked: boolean) {
  return run("POST", `/staff/${id}/lock`, { locked });
}
