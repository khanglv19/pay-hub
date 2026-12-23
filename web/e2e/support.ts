import { expect, type Browser, type Page } from "@playwright/test";

const MAILPIT = process.env.PAYHUB_MAILPIT_URL ?? "http://localhost:8025";
export const BANK = process.env.PAYHUB_BANK_URL ?? "http://localhost:8090";

/** Ví và nhân viên mẫu của profile demo. */
export const PASSWORD = "Demo@12345";
export const PIN = "246810";
export const AN = { phone: "0901000001", email: "an@payhub.local" };
export const BINH = { phone: "0901000002", email: "binh@payhub.local" };

type MailSummary = { ID: string; Created: string };

/** Mã 6 số trong thư mới nhất gửi sau thời điểm `since`. */
export async function mailedCode(email: string, since: number): Promise<string> {
  let code = "";
  await expect
    .poll(
      async () => {
        const found = await fetch(`${MAILPIT}/api/v1/search?query=${encodeURIComponent(`to:${email}`)}`);
        const { messages } = (await found.json()) as { messages: MailSummary[] };
        for (const mail of messages.filter((message) => Date.parse(message.Created) >= since)) {
          const { Text } = (await (await fetch(`${MAILPIT}/api/v1/message/${mail.ID}`)).json()) as { Text: string };
          code = /\b\d{6}\b/.exec(Text)?.[0] ?? "";
          if (code) return code;
        }
        return "";
      },
      { message: `mã gửi tới ${email}`, timeout: 15_000 },
    )
    .toMatch(/^\d{6}$/);
  return code;
}

export async function login(page: Page, phone: string) {
  await page.goto("/login");
  await page.getByLabel("Số điện thoại").fill(phone);
  await page.getByLabel("Mật khẩu").fill(PASSWORD);
  await page.getByRole("button", { name: "Đăng nhập" }).click();
  await expect(page.getByRole("heading", { name: "Số dư ví" })).toBeVisible();
}

export async function staffLogin(browser: Browser, username: string): Promise<Page> {
  const page = await (await browser.newContext()).newPage();
  await page.goto("/admin");
  await page.getByLabel("Tên đăng nhập").fill(username);
  await page.getByLabel("Mật khẩu").fill(PASSWORD);
  await page.getByRole("button", { name: "Đăng nhập" }).click();
  await expect(page.getByRole("heading", { name: "Tổng quan" })).toBeVisible();
  return page;
}

export async function balance(page: Page): Promise<number> {
  await page.goto("/");
  const text = await page.getByRole("heading", { name: "Số dư ví" }).locator("xpath=following-sibling::p[1]").innerText();
  return Number(text.replace(/\D/g, ""));
}

export async function transfer(page: Page, toPhone: string, amount: number, note: string) {
  await page.goto("/transfer");
  await page.getByLabel("Số điện thoại người nhận").fill(toPhone);
  await page.getByLabel("Số tiền").fill(String(amount));
  await page.getByLabel("Lời nhắn").fill(note);
  await page.getByRole("button", { name: "Tiếp tục" }).click();
  await page.getByLabel("Nhập mã PIN để chuyển").fill(PIN);
}
