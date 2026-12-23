package vn.payhub.bankgateway;

/** Quá hạn mà ngân hàng chưa có kết quả, cần người xem. Kết quả vẫn có thể đến sau. */
public record BankOrderStuck(String reference) {
}
