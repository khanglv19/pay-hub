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
        String mailFrom, Transfer transfer, BankTransfer bankTransfer, Bank bank) {

    /** Đơn vị là đồng. */
    public record Transfer(long minAmount, long monthlyLimit) {
    }

    /** Giới hạn mỗi lần nạp hoặc rút. */
    public record BankTransfer(long minAmount, long maxAmount) {
    }

    /** @param reviewAfter quá thời gian này mà ngân hàng chưa có kết quả thì chuyển người xử lý */
    public record Bank(URI url, String apiKey, String webhookSecret, Duration reviewAfter) {
    }
}
