import { expect, test } from "@playwright/test";

import { AN, BINH, login, mailedCode, transfer } from "./support";

test("chuyển 2 triệu từ thiết bị mới phải có mã OTP và đúng khuôn mặt", async ({ page, browser }) => {
  await login(page, AN.phone);
  await transfer(page, BINH.phone, 2_000_000, "Tiền nhà");
  await expect(page.getByRole("heading", { name: "Xác thực thêm" })).toBeVisible();
  const asked = Date.now() - 1_000;
  await page.getByRole("button", { name: "Gửi mã tới email" }).click();
  await page.getByLabel("Mã vừa gửi tới email").fill(await mailedCode(AN.email, asked));
  await page.getByRole("button", { name: "Thử với khuôn mặt người khác" }).click();
  await expect(page.getByText("Khuôn mặt không khớp với chủ ví.")).toBeVisible();
  await page.getByRole("button", { name: "Quét khuôn mặt của tôi" }).click();
  await expect(page.getByRole("heading", { name: "Đã chuyển" })).toBeVisible();

  // Trình duyệt này đã được tin cậy nên lần sau không hỏi nữa.
  await transfer(page, BINH.phone, 2_000_000, "Tiền cọc");
  await expect(page.getByRole("heading", { name: "Đã chuyển" })).toBeVisible();

  // Trả lại để chạy nhiều lần vẫn đủ số dư.
  const other = await (await browser.newContext()).newPage();
  await login(other, BINH.phone);
  await transfer(other, AN.phone, 1_999_000, "Trả lại");
  await expect(other.getByRole("heading", { name: "Đã chuyển" })).toBeVisible();
  await transfer(other, AN.phone, 1_999_000, "Trả lại");
  await expect(other.getByRole("heading", { name: "Đã chuyển" })).toBeVisible();
});
