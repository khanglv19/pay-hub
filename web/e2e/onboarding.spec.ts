import { expect, test } from "@playwright/test";

import { BANK, mailedCode } from "./support";

test("mở ví mới, liên kết ngân hàng, nạp rồi rút tiền", async ({ page, context }) => {
  const phone = `09${String(Date.now()).slice(-8)}`;
  const email = `${phone}@e2e.local`;
  const started = Date.now() - 1_000;

  await page.goto("/register");
  await page.getByLabel("Họ và tên").fill("Đỗ Thu Hà");
  await page.getByLabel("Số điện thoại").fill(phone);
  await page.getByLabel("Email").fill(email);
  await page.getByLabel("Mật khẩu").fill("MatKhau123");
  await page.getByRole("button", { name: "Tiếp tục" }).click();
  await page.getByLabel("Mã xác minh").fill(await mailedCode(email, started));

  await page.locator("[name=dateOfBirth]").fill("2000-05-20");
  await page.locator("[name=idNumber]").fill(`07${phone}`);
  await page.getByRole("button", { name: "Xác minh" }).click();
  await page.getByLabel("Mã PIN mới").fill("135790");
  await page.getByLabel("Nhập lại mã PIN").fill("135790");
  await expect(page.getByText("Bước 3 trên 3")).toBeVisible();

  // Mở một tài khoản ở ngân hàng giả lập cho đúng người này.
  const bank = await context.newPage();
  await bank.goto(BANK);
  await bank.locator("select[name=bankCode]").selectOption("CUULONG");
  await bank.locator("[name=holderName]").fill("Đỗ Thu Hà");
  await bank.locator("form:has([name=holderName]) [name=phone]").fill(phone);
  await bank.locator("form:has([name=holderName]) button").click();
  const account = /9\d{9}/.exec(await bank.locator(".notice").innerText())?.[0] ?? "";
  await bank.close();

  await page.getByText("Ngân hàng Cửu Long").click();
  await page.locator("[name=accountNo]").fill(account);
  await page.getByRole("button", { name: "Liên kết" }).click();
  await page.getByLabel("Mã từ ngân hàng").fill(await mailedCode(`${phone}@sms.bank.local`, started));
  await expect(page.getByRole("heading", { name: "Số dư ví" })).toBeVisible();

  await page.getByRole("link", { name: "Nạp tiền" }).click();
  await page.getByRole("button", { name: "500.000" }).click();
  await page.getByRole("button", { name: "Tiếp tục" }).click();
  await page.getByLabel("Nhập mã PIN để nạp").fill("135790");
  await expect(page.getByText("Thành công")).toBeVisible({ timeout: 20_000 });

  await page.goto("/withdraw");
  await page.getByLabel("Số tiền").fill("200000");
  await page.getByRole("button", { name: "Tiếp tục" }).click();
  await page.getByLabel("Nhập mã PIN để rút").fill("135790");
  await expect(page.getByText("Thành công")).toBeVisible({ timeout: 20_000 });
});
