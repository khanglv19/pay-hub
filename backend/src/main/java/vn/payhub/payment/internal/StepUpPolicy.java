package vn.payhub.payment.internal;

import java.math.BigDecimal;
import java.sql.Types;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import vn.payhub.identity.StepUps;
import vn.payhub.payment.TransactionType;
import vn.payhub.shared.ApiException;
import vn.payhub.shared.Money;
import vn.payhub.shared.PayHubProperties;
import vn.payhub.shared.VietnamTime;

/** Quyết định giao dịch nào phải có thêm OTP và khuôn mặt. */
@Component
class StepUpPolicy {

    private record Recent(BigDecimal total, int burst) {
    }

    private final JdbcClient jdbc;
    private final StepUps stepUps;
    private final PayHubProperties.StepUp rules;
    private final Clock clock;

    StepUpPolicy(JdbcClient jdbc, StepUps stepUps, PayHubProperties properties, Clock clock) {
        this.jdbc = jdbc;
        this.stepUps = stepUps;
        this.rules = properties.stepUp();
        this.clock = clock;
    }

    /**
     * Gọi khi đang giữ khóa ví và chưa lưu giao dịch, nên tổng trong ngày không bị hai giao dịch cùng lúc đọc sót.
     *
     * @return giao dịch này có dùng xác thực tăng cường không
     */
    @Transactional(propagation = Propagation.MANDATORY)
    boolean check(long userId, TransactionType type, String target, Money amount, Proof proof) {
        if (!required(userId, type, amount, proof)) {
            return false;
        }
        if (proof.stepUpId() != null
                && stepUps.consume(userId, proof.stepUpId(), StepUps.action(type.name(), target, amount))) {
            return true;
        }
        throw ApiException.forbidden("STEP_UP_REQUIRED", "Giao dịch này cần xác thực thêm bằng mã OTP và khuôn mặt.");
    }

    private boolean required(long userId, TransactionType type, Money amount, Proof proof) {
        boolean qr = type == TransactionType.QR_PAYMENT;
        Recent recent = recent(userId, qr);
        Money dayTotal = new Money(recent.total()).plus(amount);
        boolean overLimit = qr
                ? dayTotal.compareTo(Money.of(rules.qrDailyAmount())) > 0
                : amount.compareTo(Money.of(rules.singleAmount())) > 0
                        || dayTotal.compareTo(Money.of(rules.dailyAmount())) > 0;
        boolean strangeDevice = amount.compareTo(Money.of(rules.newDeviceAmount())) >= 0
                && !stepUps.isTrustedDevice(userId, proof.deviceId());
        return overLimit || strangeDevice || recent.burst() >= rules.burstCount();
    }

    Money movedToday(long userId) {
        return new Money(recent(userId, false).total());
    }

    /** Tính từ đầu ngày hoặc từ giao dịch gần nhất đã xác thực tăng cường, lấy mốc muộn hơn. */
    private Recent recent(long userId, boolean qr) {
        Instant now = clock.instant();
        Instant startOfDay = VietnamTime.startOf(VietnamTime.today(clock));
        Instant burstStart = now.minus(rules.burstWindow());
        OffsetDateTime from = (burstStart.isBefore(startOfDay) ? burstStart : startOfDay).atOffset(ZoneOffset.UTC);
        return jdbc.sql("""
                SELECT
                  NVL(SUM(CASE WHEN created_at >= :startOfDay
                    AND CASE type WHEN 'QR_PAYMENT' THEN 1 ELSE 0 END = :qr THEN amount END), 0) AS total,
                  COUNT(CASE WHEN created_at >= :burstStart THEN 1 END) AS burst
                FROM pm_transactions t
                WHERE sender_id = :userId AND created_at >= :fromTime AND status <> 'FAILED'
                  AND type IN ('TRANSFER', 'WITHDRAWAL', 'QR_PAYMENT')
                  AND created_at > (
                    SELECT NVL(MAX(s.created_at), TIMESTAMP '2000-01-01 00:00:00 +00:00') FROM pm_transactions s
                    WHERE s.sender_id = :userId AND s.created_at >= :fromTime AND s.strong_auth)""")
                .param("startOfDay", startOfDay.atOffset(ZoneOffset.UTC), Types.TIMESTAMP_WITH_TIMEZONE)
                .param("burstStart", burstStart.atOffset(ZoneOffset.UTC), Types.TIMESTAMP_WITH_TIMEZONE)
                .param("fromTime", from, Types.TIMESTAMP_WITH_TIMEZONE)
                .param("qr", qr ? 1 : 0)
                .param("userId", userId)
                .query(Recent.class)
                .single();
    }
}
