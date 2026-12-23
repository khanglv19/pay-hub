import { expect, test } from "@playwright/test";

import { AN, balance, BINH, login, staffLogin, transfer } from "./support";

test("khiếu nại, điều chỉnh hai người duyệt và nhật ký", async ({ page, browser }) => {
  await login(page, AN.phone);
  await transfer(page, BINH.phone, 10_000, "Chuyển nhầm");
  await expect(page.getByRole("heading", { name: "Đã chuyển" })).toBeVisible();
  const receipt = page.url().replace(/\?.*/, "");
  const reference = receipt.split("/").at(-1) ?? "";
  await page.getByRole("button", { name: "Báo sự cố" }).click();
  await page.getByLabel("Chuyện gì đã xảy ra?").fill(`Tôi chuyển nhầm người, mã ${reference}`);
  await page.getByRole("button", { name: "Gửi cho PayHub" }).click();
  await expect(page.getByText("PayHub đang kiểm tra")).toBeVisible();
  const before = await balance(page);

  const support = await staffLogin(browser, "hotro");
  await expect(support.getByRole("link", { name: "Nhật ký" })).toHaveCount(0);
  await support.getByRole("link", { name: "Khiếu nại", exact: true }).click();
  const dispute = support.getByRole("article").filter({ hasText: reference });
  await dispute.getByLabel("Trả lời").fill("PayHub hoàn lại 10.000đ cho bạn.");
  await dispute.getByRole("button", { name: "Gửi trả lời" }).click();
  await expect(dispute.getByText("Đã trả lời")).toBeVisible();

  await support.getByRole("link", { name: "Điều chỉnh", exact: true }).click();
  await support.getByText("Lập phiếu mới").click();
  await support.getByLabel("Số điện thoại khách").fill(AN.phone);
  await support.getByLabel("Số tiền").fill("10000");
  await support.getByLabel("Lý do").fill(`Bồi thường ${reference}`);
  await support.getByRole("button", { name: "Lập phiếu" }).click();
  await expect(support.getByText("Đã lập phiếu")).toBeVisible();
  await expect(support.getByRole("row").filter({ hasText: reference })).toContainText("Chờ kế toán");
  expect(await balance(page)).toBe(before);

  const accountant = await staffLogin(browser, "ketoan1");
  await accountant.getByRole("link", { name: "Điều chỉnh", exact: true }).click();
  const slip = accountant.getByRole("row").filter({ hasText: reference });
  await slip.getByRole("button", { name: "Duyệt" }).click();
  await expect(slip).toContainText("Đã duyệt");
  await slip.getByRole("link").click();
  await expect(accountant.getByRole("heading", { name: "Bút toán trên sổ cái" })).toBeVisible();
  await expect(accountant.getByText("Doanh thu phí")).toBeVisible();
  expect(await balance(page)).toBe(before + 10_000);
  await page.goto(receipt);
  await expect(page.getByText("PayHub hoàn lại 10.000đ cho bạn.")).toBeVisible();

  const admin = await staffLogin(browser, "admin");
  await admin.getByRole("link", { name: "Nhật ký" }).click();
  await expect(admin.getByRole("row").filter({ hasText: "Duyệt phiếu điều chỉnh" }).first()).toBeVisible();
});

test("khóa ví thì khách không chuyển được tiền", async ({ page, browser }) => {
  const support = await staffLogin(browser, "hotro");
  await support.goto(`/admin/customers?q=${BINH.phone}`);
  await support.getByRole("link", { name: BINH.phone }).click();
  await support.getByLabel("Lý do").fill("Khách báo mất điện thoại");
  await support.getByRole("button", { name: "Khóa ví" }).click();
  await expect(support.getByText("Đang khóa")).toBeVisible();
  try {
    await login(page, BINH.phone);
    await expect(page.getByText("Ví của bạn đang bị tạm khóa")).toBeVisible();
    await transfer(page, AN.phone, 5_000, "");
    await expect(page.getByRole("alert").filter({ hasText: "khóa" }).last()).toBeVisible();
  } finally {
    await support.getByLabel("Lý do").fill("Khách đã xác minh lại");
    await support.getByRole("button", { name: "Mở khóa" }).click();
    await expect(support.getByText("Bình thường")).toBeVisible();
  }
});

test("chưa đăng nhập nhân viên thì không vào được khu vận hành", async ({ page }) => {
  await login(page, AN.phone);
  await page.goto("/admin/transactions");
  await expect(page.getByRole("heading", { name: "PayHub vận hành" })).toBeVisible();
});
