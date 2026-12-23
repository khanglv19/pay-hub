package vn.payhub.identity.internal;

import java.sql.Types;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import vn.payhub.identity.StepUps;
import vn.payhub.shared.ApiException;
import vn.payhub.shared.DataCrypto;
import vn.payhub.shared.Money;

@Service
class StepUpService implements StepUps {

    /** Hai mẫu có sẵn thay cho camera: khuôn mặt chính chủ và khuôn mặt người khác. */
    enum FaceSample {
        OWNER, SOMEONE_ELSE
    }

    private static final Duration VALID_FOR = Duration.ofMinutes(5);

    private final JdbcClient jdbc;
    private final UserRepository users;
    private final OtpService otps;
    private final Clock clock;

    StepUpService(JdbcClient jdbc, UserRepository users, OtpService otps, Clock clock) {
        this.jdbc = jdbc;
        this.users = users;
        this.otps = otps;
        this.clock = clock;
    }

    @Transactional
    public String request(long userId, String type, String target, Money amount) {
        User user = users.lockById(userId).orElseThrow();
        otps.issue(user, Otp.Purpose.STEP_UP, "xác nhận giao dịch " + amount.display());
        String id = UUID.randomUUID().toString();
        jdbc.sql("INSERT INTO id_step_ups (id, user_id, action, created_at) VALUES (:id, :userId, :action, :now)")
                .param("id", id)
                .param("userId", userId)
                .param("action", StepUps.action(type, target, amount))
                .param("now", at(clock.instant()), Types.TIMESTAMP_WITH_TIMEZONE)
                .update();
        return id;
    }

    @Transactional(noRollbackFor = ApiException.class)
    public void verify(long userId, String stepUpId, String otp, FaceSample face, String deviceId) {
        User user = users.lockById(userId).orElseThrow();
        if (face != FaceSample.OWNER) {
            throw ApiException.unprocessable("FACE_MISMATCH", "Khuôn mặt không khớp với chủ ví.");
        }
        otps.verify(user, Otp.Purpose.STEP_UP, otp);
        OffsetDateTime now = at(clock.instant());
        int updated = jdbc.sql("""
                UPDATE id_step_ups SET verified_at = :now
                WHERE id = :id AND user_id = :userId AND verified_at IS NULL AND created_at > :oldest""")
                .param("now", now, Types.TIMESTAMP_WITH_TIMEZONE)
                .param("id", stepUpId)
                .param("userId", userId)
                .param("oldest", now.minus(VALID_FOR), Types.TIMESTAMP_WITH_TIMEZONE)
                .update();
        if (updated == 0) {
            throw ApiException.unprocessable("OTP_EXPIRED", "Mã đã hết hiệu lực, vui lòng yêu cầu mã mới.");
        }
        if (deviceId != null && !isTrustedDevice(userId, deviceId)) {
            jdbc.sql("INSERT INTO id_devices (user_id, device_hash, trusted_at) VALUES (:userId, :hash, :now)")
                    .param("userId", userId)
                    .param("hash", DataCrypto.sha256(deviceId))
                    .param("now", now, Types.TIMESTAMP_WITH_TIMEZONE)
                    .update();
        }
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean consume(long userId, String stepUpId, String action) {
        OffsetDateTime now = at(clock.instant());
        return jdbc.sql("""
                UPDATE id_step_ups SET used_at = :now
                WHERE id = :id AND user_id = :userId AND action = :action AND used_at IS NULL AND verified_at > :oldest""")
                .param("now", now, Types.TIMESTAMP_WITH_TIMEZONE)
                .param("id", stepUpId)
                .param("userId", userId)
                .param("action", action)
                .param("oldest", now.minus(VALID_FOR), Types.TIMESTAMP_WITH_TIMEZONE)
                .update() == 1;
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isTrustedDevice(long userId, String deviceId) {
        return deviceId != null && jdbc.sql("""
                SELECT COUNT(*) FROM id_devices WHERE user_id = :userId AND device_hash = :hash""")
                .param("userId", userId)
                .param("hash", DataCrypto.sha256(deviceId))
                .query(Integer.class).single() > 0;
    }

    private static OffsetDateTime at(Instant instant) {
        return instant.atOffset(ZoneOffset.UTC);
    }
}
