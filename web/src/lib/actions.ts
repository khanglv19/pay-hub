"use server";

import { randomUUID } from "node:crypto";

import { revalidatePath } from "next/cache";
import { cookies } from "next/headers";
import { redirect } from "next/navigation";

import { api, type Failure } from "./api";
import { deviceHeader } from "./device";
import { ACCESS_COOKIE, REFRESH_COOKIE, sessionCookies, type Tokens } from "./session";
import type { ActionFailure, FormState, QrCode, StepUpAction, Transaction } from "./types";

const field = (form: FormData, name: string) => String(form.get(name) ?? "");

async function openSession(tokens: Tokens) {
  const store = await cookies();
  sessionCookies(tokens).forEach(({ name, value, options }) => store.set(name, value, options));
}

export async function login(_: FormState, form: FormData): Promise<FormState> {
  const phone = field(form, "phone");
  const result = await api<Tokens>("POST", "/auth/login", {
    anonymous: true,
    body: { phone, password: field(form, "password") },
  });
  if (!result.ok) {
    if (result.code === "EMAIL_NOT_VERIFIED") {
      redirect(`/verify?phone=${encodeURIComponent(phone)}`);
    }
    return { error: result.message };
  }
  await openSession(result.data);
  redirect("/");
}

export async function register(_: FormState, form: FormData): Promise<FormState> {
  const phone = field(form, "phone");
  const result = await api("POST", "/auth/register", {
    anonymous: true,
    body: { phone, email: field(form, "email"), fullName: field(form, "fullName"), password: field(form, "password") },
  });
  if (!result.ok) return { error: result.message };
  redirect(`/verify?phone=${encodeURIComponent(phone)}`);
}

export async function verifyEmail(phone: string, code: string): Promise<FormState> {
  const result = await api<Tokens>("POST", "/auth/verify-email", { anonymous: true, body: { phone, code } });
  if (!result.ok) return { error: result.message };
  await openSession(result.data);
  redirect("/onboarding");
}

export async function resendOtp(phone: string): Promise<FormState> {
  const result = await api("POST", "/auth/resend-otp", { anonymous: true, body: { phone } });
  return result.ok ? undefined : { error: result.message };
}

export async function logout() {
  const store = await cookies();
  const refreshToken = store.get(REFRESH_COOKIE)?.value;
  if (refreshToken) {
    await api("POST", "/auth/logout", { anonymous: true, body: { refreshToken } });
  }
  store.delete(ACCESS_COOKIE);
  store.delete(REFRESH_COOKIE);
  redirect("/login");
}

export async function submitKyc(_: FormState, form: FormData): Promise<FormState> {
  const result = await api("POST", "/kyc", {
    body: {
      fullName: field(form, "fullName"),
      dateOfBirth: field(form, "dateOfBirth"),
      idNumber: field(form, "idNumber"),
    },
  });
  if (!result.ok) return { error: result.message };
  redirect("/onboarding");
}

export async function createPin(pin: string): Promise<FormState> {
  const result = await api("POST", "/pin", { body: { pin } });
  if (!result.ok) return { error: result.message };
  redirect("/onboarding");
}

export async function requestPinReset(): Promise<FormState> {
  const result = await api("POST", "/pin/reset-otp");
  return result.ok ? undefined : { error: result.message };
}

export async function resetPin(otp: string, newPin: string): Promise<FormState> {
  const result = await api("POST", "/pin/reset", { body: { otp, newPin } });
  return result.ok ? undefined : { error: result.message };
}

export async function requestPasswordReset(phone: string): Promise<FormState> {
  const result = await api("POST", "/auth/password/reset-otp", { anonymous: true, body: { phone } });
  return result.ok ? undefined : { error: result.message };
}

export async function resetPassword(phone: string, code: string, newPassword: string): Promise<Failure> {
  const result = await api("POST", "/auth/password/reset", { anonymous: true, body: { phone, code, newPassword } });
  if (!result.ok) return result;
  redirect("/login?reset=1");
}

export type LinkDraft = { ok: true; requestId: string; accountMasked: string } | Failure;

export async function requestBankLink(bankCode: string, accountNo: string): Promise<LinkDraft> {
  const result = await api<{ requestId: string; accountMasked: string }>("POST", "/linked-accounts", {
    body: { bankCode, accountNo },
  });
  return result.ok ? { ok: true, ...result.data } : result;
}

export async function confirmBankLink(requestId: string, otp: string): Promise<Failure> {
  const result = await api("POST", `/linked-accounts/${encodeURIComponent(requestId)}/confirm`, { body: { otp } });
  if (!result.ok) return result;
  redirect("/");
}

/** Mọi giao dịch trừ tiền đều đi qua đây: khóa chống lặp, thiết bị và lần xác thực tăng cường nếu có. */
async function pay(
  path: string,
  body: Record<string, unknown>,
  { idempotencyKey, stepUpId }: { idempotencyKey: string; stepUpId?: string },
): Promise<Failure> {
  const result = await api<Transaction>("POST", path, {
    body,
    headers: {
      "Idempotency-Key": idempotencyKey,
      ...(await deviceHeader()),
      ...(stepUpId && { "X-Step-Up": stepUpId }),
    },
  });
  if (!result.ok) return result;
  redirect(`/transactions/${result.data.reference}?new=1`);
}

export async function requestStepUp(action: StepUpAction): Promise<{ ok: true; id: string } | Failure> {
  const result = await api<{ id: string }>("POST", "/step-ups", { body: action });
  return result.ok ? { ok: true, id: result.data.id } : result;
}

export async function verifyStepUp(id: string, otp: string, face: "OWNER" | "SOMEONE_ELSE"): Promise<ActionFailure> {
  const result = await api("POST", `/step-ups/${encodeURIComponent(id)}/verify`, {
    body: { otp, face },
    headers: await deviceHeader(),
  });
  return result.ok ? undefined : result;
}

export async function newIdempotencyKey(): Promise<string> {
  return randomUUID();
}

export async function moveBankMoney(request: {
  kind: "topups" | "withdrawals";
  amount: number;
  pin: string;
  idempotencyKey: string;
  stepUpId?: string;
}): Promise<Failure> {
  const { kind, amount, pin, ...proof } = request;
  return pay(`/${kind}`, { amount, pin }, proof);
}

export type TransferDraft = { ok: true; phone: string; maskedName: string; idempotencyKey: string } | Failure;

/** Mỗi lần sang bước xác nhận là một yêu cầu mới; bấm lại ở bước xác nhận vẫn dùng khóa cũ nên không trừ tiền hai lần. */
export async function prepareTransfer(phone: string): Promise<TransferDraft> {
  const result = await api<{ phone: string; maskedName: string }>(
    "GET",
    `/recipients?phone=${encodeURIComponent(phone)}`,
  );
  return result.ok ? { ok: true, ...result.data, idempotencyKey: randomUUID() } : result;
}

export async function transfer(request: {
  receiverPhone: string;
  amount: number;
  note: string;
  pin: string;
  idempotencyKey: string;
  stepUpId?: string;
}): Promise<Failure> {
  const { idempotencyKey, stepUpId, ...body } = request;
  return pay("/transfers", body, { idempotencyKey, stepUpId });
}

export async function payQr(request: {
  code: string;
  amount: number;
  pin: string;
  idempotencyKey: string;
  stepUpId?: string;
}): Promise<Failure> {
  const { idempotencyKey, stepUpId, ...body } = request;
  return pay("/qr-payments", body, { idempotencyKey, stepUpId });
}

export async function refund(request: { reference: string; pin: string; idempotencyKey: string }): Promise<Failure> {
  const { idempotencyKey, ...body } = request;
  return pay("/merchant/refunds", body, { idempotencyKey });
}

export async function openShop(_: FormState, form: FormData): Promise<FormState> {
  const result = await api("POST", "/merchant", { body: { shopName: field(form, "shopName") } });
  if (!result.ok) return { error: result.message };
  redirect("/shop");
}

export async function createQrCode(amount: number, description: string): Promise<ActionFailure> {
  const result = await api<QrCode>("POST", "/merchant/qr-codes", { body: { amount, description } });
  if (!result.ok) return result;
  redirect(`/shop/qr/${result.data.code}`);
}

export async function openDispute(reference: string, message: string): Promise<ActionFailure> {
  const result = await api("POST", "/disputes", { body: { reference, message } });
  if (!result.ok) return result;
  revalidatePath(`/transactions/${reference}`);
  return undefined;
}
