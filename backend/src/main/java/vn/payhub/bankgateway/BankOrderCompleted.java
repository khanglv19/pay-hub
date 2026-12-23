package vn.payhub.bankgateway;

/**
 * Ngân hàng đã có kết quả cuối. Phát đúng một lần cho mỗi lệnh, trong cùng transaction chốt lệnh, nên bên nghe phải
 * nghe đồng bộ để tiền và lệnh cùng thành công hoặc cùng bị hủy.
 *
 * @param reason mã lỗi của ngân hàng khi thất bại
 */
public record BankOrderCompleted(String reference, boolean succeeded, String reason) {
}
