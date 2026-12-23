import type { Transaction } from "./types";

export const STATUS_LABEL: Record<Transaction["status"], string> = {
  PROCESSING: "Đang xử lý",
  SUCCEEDED: "Thành công",
  FAILED: "Thất bại",
  NEEDS_REVIEW: "Đang kiểm tra",
};
