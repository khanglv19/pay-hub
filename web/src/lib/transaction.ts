import type { Transaction, TransactionType } from "./types";

export const STATUS_LABEL: Record<Transaction["status"], string> = {
  PROCESSING: "Đang xử lý",
  SUCCEEDED: "Thành công",
  FAILED: "Thất bại",
  NEEDS_REVIEW: "Đang kiểm tra",
};

export const TYPE_LABEL: Record<TransactionType, string> = {
  TRANSFER: "Chuyển tiền",
  TOP_UP: "Nạp tiền",
  WITHDRAWAL: "Rút tiền",
  QR_PAYMENT: "Thanh toán QR",
  REFUND: "Hoàn tiền",
  ADJUSTMENT: "Điều chỉnh",
};
