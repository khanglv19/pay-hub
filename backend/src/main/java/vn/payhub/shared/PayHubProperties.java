package vn.payhub.shared;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param jwtSecret khóa ký access token, ít nhất 32 byte
 * @param dataKey   khóa AES-256 dạng base64, dùng mã hóa số giấy tờ và băm OTP
 */
@ConfigurationProperties("payhub")
public record PayHubProperties(String jwtSecret, String dataKey, Duration accessTokenTtl, Duration refreshTokenTtl,
        String mailFrom, Transfer transfer) {

    /** Đơn vị là đồng. */
    public record Transfer(long minAmount, long monthlyLimit) {
    }
}
