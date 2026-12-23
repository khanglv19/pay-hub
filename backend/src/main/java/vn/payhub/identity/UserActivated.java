package vn.payhub.identity;

/** Người dùng đã xác minh email, eKYC và tạo PIN; từ đây được phép có ví. */
public record UserActivated(long userId) {
}
