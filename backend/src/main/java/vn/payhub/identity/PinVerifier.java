package vn.payhub.identity;

public interface PinVerifier {

    /**
     * Gọi ngoài transaction của giao dịch: lần nhập sai phải được lưu lại kể cả khi giao dịch bị hủy.
     *
     * @throws vn.payhub.shared.ApiException nếu PIN sai hoặc đang bị khóa
     */
    void verify(long userId, String pin);
}
