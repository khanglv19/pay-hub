package vn.payhub.identity;

/** Người dùng đã xác minh email, eKYC, tạo PIN và liên kết ngân hàng; từ đây được phép có ví. */
public record UserActivated(long userId) {
}
