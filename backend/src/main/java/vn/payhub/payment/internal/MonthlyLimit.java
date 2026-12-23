package vn.payhub.payment.internal;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.YearMonth;
import java.time.ZoneId;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import vn.payhub.shared.ApiException;
import vn.payhub.shared.Money;
import vn.payhub.shared.PayHubProperties;

/** Tổng tiền ra trong tháng, tính theo giờ Việt Nam. */
@Component
class MonthlyLimit {

    private static final ZoneId VIETNAM = ZoneId.of("Asia/Ho_Chi_Minh");

    private final JdbcClient jdbc;
    private final PayHubProperties properties;
    private final Clock clock;

    MonthlyLimit(JdbcClient jdbc, PayHubProperties properties, Clock clock) {
        this.jdbc = jdbc;
        this.properties = properties;
        this.clock = clock;
    }

    Money used(long userId) {
        return new Money(jdbc.sql("SELECT used_amount FROM pm_limit_usages WHERE user_id = :userId AND period = :period")
                .param("userId", userId)
                .param("period", period())
                .query(BigDecimal.class)
                .optional()
                .orElse(BigDecimal.ZERO));
    }

    /** Bên gọi phải đang giữ khóa ví của người chuyển, nếu không hai giao dịch có thể cùng đọc một số đã dùng. */
    @Transactional(propagation = Propagation.MANDATORY)
    void consume(long userId, Money amount) {
        Money newUsed = used(userId).plus(amount);
        if (newUsed.compareTo(limit()) > 0) {
            throw ApiException.unprocessable("MONTHLY_LIMIT_EXCEEDED", "Bạn đã vượt hạn mức giao dịch trong tháng.");
        }
        jdbc.sql("""
                MERGE INTO pm_limit_usages u
                USING (SELECT :userId AS user_id, :period AS period FROM dual) s
                ON (u.user_id = s.user_id AND u.period = s.period)
                WHEN MATCHED THEN UPDATE SET u.used_amount = :used
                WHEN NOT MATCHED THEN INSERT (user_id, period, used_amount) VALUES (s.user_id, s.period, :used)""")
                .param("userId", userId)
                .param("period", period())
                .param("used", newUsed.value())
                .update();
    }

    Money limit() {
        return Money.of(properties.transfer().monthlyLimit());
    }

    private String period() {
        return YearMonth.now(clock.withZone(VIETNAM)).toString();
    }
}
