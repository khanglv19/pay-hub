package vn.payhub.payment.internal;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import vn.payhub.payment.TransactionType;
import vn.payhub.shared.Money;

/** Biểu phí nằm trong bảng để đổi được mà không sửa code. */
@Component
class FeeRules {

    /** @param rateBps phần vạn: 100 là 1% */
    record FeeRule(TransactionType type, Money fixedFee, int rateBps) {

        Money feeFor(Money amount) {
            BigDecimal variable = amount.value().multiply(BigDecimal.valueOf(rateBps))
                    .divide(BigDecimal.valueOf(10_000), 0, RoundingMode.DOWN);
            return fixedFee.plus(new Money(variable));
        }
    }

    private final JdbcClient jdbc;

    FeeRules(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    Money feeFor(TransactionType type, Money amount) {
        return all().stream().filter(rule -> rule.type() == type).findFirst().orElseThrow().feeFor(amount);
    }

    List<FeeRule> all() {
        return jdbc.sql("SELECT type, fixed_fee, rate_bps FROM pm_fee_rules WHERE type <> 'QR_PAYMENT' ORDER BY type")
                .query((rs, row) -> new FeeRule(TransactionType.valueOf(rs.getString("type")),
                        new Money(rs.getBigDecimal("fixed_fee")), rs.getInt("rate_bps")))
                .list();
    }
}
