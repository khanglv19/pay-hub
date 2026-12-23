package vn.payhub.identity.internal;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import vn.payhub.shared.ApiException;
import vn.payhub.shared.DataCrypto;
import vn.payhub.shared.EmailSender;

/** Bên gọi phải khóa dòng user trước, nhờ vậy hai lần thử mã cùng lúc không qua mặt được bộ đếm. */
@Service
@Transactional(propagation = Propagation.MANDATORY, noRollbackFor = ApiException.class)
class OtpService {

    private final OtpRepository otps;
    private final DataCrypto crypto;
    private final EmailSender emailSender;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    OtpService(OtpRepository otps, DataCrypto crypto, EmailSender emailSender, Clock clock) {
        this.otps = otps;
        this.crypto = crypto;
        this.emailSender = emailSender;
        this.clock = clock;
    }

    void issue(User user, Otp.Purpose purpose) {
        issue(user, purpose, switch (purpose) {
            case VERIFY_EMAIL -> "xác minh email";
            case RESET_PIN -> "đặt lại mã PIN";
            case RESET_PASSWORD -> "đặt lại mật khẩu";
            case STEP_UP -> "xác nhận giao dịch";
        });
    }

    void issue(User user, Otp.Purpose purpose, String action) {
        Instant now = clock.instant();
        otps.findFirstByUserIdAndPurposeOrderByIdDesc(user.id(), purpose)
                .filter(previous -> !previous.canResend(now))
                .ifPresent(previous -> {
                    throw ApiException.tooManyRequests("Mã vừa được gửi, vui lòng đợi 60 giây rồi thử lại.");
                });
        String code = "%06d".formatted(random.nextInt(1_000_000));
        otps.save(new Otp(user.id(), purpose, hash(user, purpose, code), now));
        emailSender.sendAfterCommit(user.email(), "Mã " + action + " PayHub", """
                Mã %s của bạn là: %s

                Mã có hiệu lực trong 5 phút. PayHub không bao giờ hỏi bạn mã này, đừng đưa cho bất kỳ ai.
                """.formatted(action, code));
    }

    void verify(User user, Otp.Purpose purpose, String code) {
        Instant now = clock.instant();
        Otp otp = otps.findFirstByUserIdAndPurposeOrderByIdDesc(user.id(), purpose)
                .filter(candidate -> candidate.usable(now))
                .orElseThrow(() -> ApiException.unprocessable("OTP_EXPIRED",
                        "Mã đã hết hiệu lực, vui lòng yêu cầu mã mới."));
        otp.attempted();
        if (!DataCrypto.sameHash(otp.codeHash(), hash(user, purpose, code))) {
            throw ApiException.unprocessable("OTP_INCORRECT", "Mã không đúng.");
        }
        otp.consume(now);
    }

    private String hash(User user, Otp.Purpose purpose, String code) {
        return crypto.hmac("otp:" + purpose + ":" + user.id() + ":" + code);
    }
}
