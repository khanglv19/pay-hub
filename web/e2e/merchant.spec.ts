import { expect, test } from "@playwright/test";

import { AN, balance, BINH, login, PIN } from "./support";

test("khách quét ảnh QR để trả tiền, cửa hàng thấy ngay rồi hoàn lại", async ({ page, browser }) => {
  const shop = await (await browser.newContext()).newPage();
  await login(shop, BINH.phone);
  await shop.getByRole("link", { name: "Cửa hàng" }).click();
  const newShop = shop.getByRole("button", { name: "Mở cửa hàng" });
  await expect(newShop.or(shop.getByRole("button", { name: "Tạo mã QR" }))).toBeVisible();
  if (await newShop.isVisible()) {
    await shop.getByLabel("Tên cửa hàng").fill("Cà phê Góc Phố");
    await newShop.click();
  }
  await shop.getByLabel("Số tiền").fill("45000");
  await shop.getByLabel("Nội dung").fill("2 cà phê sữa");
  await shop.getByRole("button", { name: "Tạo mã QR" }).click();
  await expect(shop.getByText("Đang chờ khách trả")).toBeVisible();
  const image = await shop.getByRole("img", { name: /Mã QR/ }).screenshot();

  await login(page, AN.phone);
  const before = await balance(page);
  await page.getByRole("link", { name: "Quét QR" }).click();
  await page.getByLabel("Chọn ảnh mã QR").setInputFiles({ name: "qr.png", mimeType: "image/png", buffer: image });
  await expect(page.getByText("2 cà phê sữa")).toBeVisible();
  await page.getByLabel("Nhập mã PIN để trả").fill(PIN);
  await expect(page.getByRole("heading", { name: "Đã trả cửa hàng" })).toBeVisible();
  const receipt = page.url().replace(/\?.*/, "");
  expect(await balance(page)).toBe(before - 45_000);

  await expect(shop.getByText("Khách đã trả tiền")).toBeVisible({ timeout: 20_000 });
  await shop.getByRole("link", { name: "Xem giao dịch" }).click();
  await expect(shop.getByText("Thực nhận")).toBeVisible();
  await shop.getByRole("button", { name: "Hoàn tiền cho khách" }).click();
  await shop.getByLabel("Nhập mã PIN để hoàn tiền").fill(PIN);
  await expect(shop.getByRole("heading", { name: "Đã hoàn tiền" })).toBeVisible();

  expect(await balance(page)).toBe(before);
  await page.goto(receipt);
  await expect(page.getByText("xem giao dịch hoàn")).toBeVisible();
});

test("mã lạ bị từ chối", async ({ page }) => {
  await login(page, AN.phone);
  await page.goto("/pay");
  await page.getByLabel("Hoặc nhập mã").fill("https://example.com");
  await page.getByRole("button", { name: "Tiếp tục" }).click();
  await expect(page.getByText("Đây không phải mã QR của PayHub.")).toBeVisible();
  await page.goto("/pay/QRKHONGCO123");
  await expect(page.getByText("Không tìm thấy mã QR này.")).toBeVisible();
});
