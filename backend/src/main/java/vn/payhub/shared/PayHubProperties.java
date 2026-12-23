package vn.payhub.shared;

import java.net.URI;
import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param jwtSecret khóa ký access token, ít nhất 32 byte
 * @param dataKey   khóa AES-256 dạng base64, dùng mã hóa số giấy tờ và băm OTP
 */
@ConfigurationProperties("payhub")
public record PayHubProperties(String jwtSecret, String dataKey, Duration accessTokenTtl, Duration refreshTokenTtl,
        String mailFrom, Transfer transfer, StepUp stepUp, BankTransfer bankTransfer, Bank bank) {

    /** Đơn vị là đồng. */
    public record Transfer(long minAmount, long monthlyLimit) {
    }

    /**
     * Ngưỡng phải xác thực tăng cường, theo Quyết định 2345 của Ngân hàng Nhà nước.
     *
     * @param singleAmount một lần chuyển hoặc rút vượt mức này
     * @param dailyAmount tổng chuyển và rút trong ngày, tính từ lần xác thực gần nhất
     * @param qrDailyAmount tổng thanh toán QR trong ngày
     * @param newDeviceAmount từ mức này, thiết bị lạ phải xác thực
     * @param burstCount số giao dịch liên tiếp trong {@code burstWindow} thì coi là bất thường
     */
    public record StepUp(long singleAmount, long dailyAmount, long qrDailyAmount, long newDeviceAmount, int burstCount,
            Duration burstWindow) {
    }

    /** Giới hạn mỗi lần nạp hoặc rút. */
    public record BankTransfer(long minAmount, long maxAmount) {
    }

    /** @param reviewAfter quá thời gian này mà ngân hàng chưa có kết quả thì chuyển người xử lý */
    public record Bank(URI url, String apiKey, String webhookSecret, Duration reviewAfter) {
    }
}
