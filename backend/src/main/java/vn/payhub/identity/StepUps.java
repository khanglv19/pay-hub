package vn.payhub.identity;

/** Xác thực tăng cường cho giao dịch lớn hoặc bất thường: OTP và khuôn mặt (giả lập). */
public interface StepUps {

    /**
     * Dùng một lần xác thực đã xong, trong transaction của giao dịch: giao dịch bị hủy thì lần xác thực còn nguyên.
     *
     * @param action đúng việc đã xác thực, tạo bằng {@link #action}
     * @return false nếu chưa xác thực, đã dùng, quá 5 phút hoặc xác thực cho việc khác
     */
    boolean consume(long userId, String stepUpId, String action);

    /** Thiết bị đã từng qua xác thực tăng cường của người này. */
    boolean isTrustedDevice(long userId, String deviceId);

    static String action(String type, String target, Object amount) {
        return type + "|" + target + "|" + amount;
    }
}
