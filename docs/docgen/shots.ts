/**
 * Chụp màn hình và sơ đồ cho tài liệu. Cần hệ thống đang chạy với dữ liệu demo, nên chạy `npm run e2e` trong web trước
 * để có giao dịch mẫu: npx playwright install chromium; node shots.ts
 */
import { chromium, type Page } from "playwright";

const WEB = process.env.PAYHUB_WEB_URL ?? "http://localhost:3100";
const BANK = process.env.PAYHUB_BANK_URL ?? "http://localhost:8090";
const PASSWORD = "Demo@12345";
const file = (name: string) => `${import.meta.dirname}/img/${name}.png`;

const browser = await chromium.launch();
const phone = await (await browser.newContext({ viewport: { width: 390, height: 844 }, deviceScaleFactor: 2 })).newPage();
const desktop = await (await browser.newContext({ viewport: { width: 1360, height: 820 }, deviceScaleFactor: 1.5 })).newPage();

async function shot(page: Page, name: string, path?: string) {
  if (path) await page.goto(WEB + path);
  await page.evaluate(() => document.fonts.ready);
  await page.screenshot({ path: file(name) });
}

async function customer(number: string) {
  await phone.context().clearCookies();
  await phone.goto(`${WEB}/login`);
  await phone.getByLabel("Số điện thoại").fill(number);
  await phone.getByLabel("Mật khẩu").fill(PASSWORD);
  await phone.getByRole("button", { name: "Đăng nhập" }).click();
  await phone.waitForURL(`${WEB}/`);
}

async function staff(username: string) {
  await desktop.context().clearCookies();
  await desktop.goto(`${WEB}/admin/login`);
  await desktop.getByLabel("Tên đăng nhập").fill(username);
  await desktop.getByLabel("Mật khẩu").fill(PASSWORD);
  await desktop.getByRole("button", { name: "Đăng nhập" }).click();
  await desktop.waitForURL(`${WEB}/admin`);
}

await customer("0901000002");
await shot(phone, "shop", "/shop");
await phone.getByLabel("Số tiền").fill("65000");
await phone.getByLabel("Nội dung").fill("Trà đào, bánh mì");
await phone.getByRole("button", { name: "Tạo mã QR" }).click();
await phone.waitForURL("**/shop/qr/**");
await shot(phone, "qr");
const payPath = new URL(phone.url()).pathname.replace("/shop/qr/", "/pay/");

await customer("0901000001");
await shot(phone, "home", "/");
await shot(phone, "pay", payPath);
await shot(phone, "top-up", "/top-up");
await phone.goto(`${WEB}/transfer`);
await phone.getByLabel("Số điện thoại người nhận").fill("0901000003");
await phone.getByLabel("Số tiền").fill("3000000");
await phone.getByLabel("Lời nhắn").fill("Tiền nhà");
await phone.getByRole("button", { name: "Tiếp tục" }).click();
await phone.getByLabel("Nhập mã PIN để chuyển").fill("246810");
await phone.getByRole("button", { name: "Gửi mã tới email" }).click();
await phone.getByLabel("Mã vừa gửi tới email").fill("123456");
await phone.getByRole("button", { name: "Quét khuôn mặt của tôi" }).scrollIntoViewIfNeeded();
await shot(phone, "step-up");
await phone.goto(`${WEB}/history`);
await phone.getByRole("link", { name: /Tiền cọc/ }).first().click();
await phone.waitForURL("**/transactions/**");
await shot(phone, "receipt");

await staff("ketoan1");
await desktop.goto(`${WEB}/admin/reconciliation`);
await desktop.getByRole("button", { name: "Đối soát ngày này" }).click();
await desktop.getByText("Đã đối soát xong.").waitFor();
await shot(desktop, "admin-reconciliation");
await staff("admin");
await shot(desktop, "admin-overview", "/admin");
await shot(desktop, "admin-adjustments", "/admin/adjustments");
await shot(desktop, "admin-audit", "/admin/audit");
await desktop.goto(`${WEB}/admin/transactions?type=QR_PAYMENT`);
await desktop.locator("tbody a").first().click();
await desktop.getByRole("heading", { name: "Bút toán trên sổ cái" }).waitFor();
await shot(desktop, "admin-transaction");
await desktop.goto(BANK);
await desktop.screenshot({ path: file("bank") });

await desktop.goto(`file://${import.meta.dirname}/diagrams.html`);
for (const id of ["architecture", "transfer", "withdrawal", "database"]) {
  await desktop.locator(`#${id}`).screenshot({ path: file(`diagram-${id}`) });
}
await browser.close();
