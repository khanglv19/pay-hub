import { defineConfig, devices } from "@playwright/test";

/** Chạy trên cả hệ thống đang bật bằng Docker Compose, với dữ liệu demo. */
export default defineConfig({
  testDir: "e2e",
  // Các kịch bản dùng chung ví mẫu nên chạy lần lượt.
  workers: 1,
  timeout: 60_000,
  reporter: "list",
  use: {
    baseURL: process.env.PAYHUB_WEB_URL ?? "http://localhost:3100",
    locale: "vi-VN",
    screenshot: "only-on-failure",
  },
  projects: [
    { name: "ví", testIgnore: /backoffice/, use: { ...devices["Pixel 7"] } },
    { name: "vận hành", testMatch: /backoffice/, use: { ...devices["Desktop Chrome"] } },
  ],
});
