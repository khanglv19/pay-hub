package vn.payhub.payment.internal;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import vn.payhub.payment.PaymentOperations.FeeRule;
import vn.payhub.payment.TransactionType;
import vn.payhub.shared.ApiException;
import vn.payhub.shared.Money;

/** Biểu phí nằm trong bảng để đổi được mà không sửa code. */
@Component
class FeeRules {

    private final JdbcClient jdbc;

    FeeRules(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Phần theo tỷ lệ làm tròn xuống, có lợi cho khách. */
    Money feeFor(TransactionType type, Money amount) {
        FeeRule rule = all().stream().filter(candidate -> candidate.type() == type).findFirst().orElseThrow();
        BigDecimal variable = amount.value().multiply(BigDecimal.valueOf(rule.rateBps()))
                .divide(BigDecimal.valueOf(10_000), 0, RoundingMode.DOWN);
        return rule.fixedFee().plus(new Money(variable));
    }

    List<FeeRule> all() {
        return jdbc.sql("SELECT type, fixed_fee, rate_bps FROM pm_fee_rules ORDER BY type")
                .query((rs, row) -> new FeeRule(TransactionType.valueOf(rs.getString("type")),
                        new Money(rs.getBigDecimal("fixed_fee")), rs.getInt("rate_bps")))
                .list();
    }

    void change(FeeRule rule) {
        int updated = jdbc.sql("UPDATE pm_fee_rules SET fixed_fee = :fixed, rate_bps = :rate WHERE type = :type")
                .param("fixed", rule.fixedFee().value())
                .param("rate", rule.rateBps())
                .param("type", rule.type().name())
                .update();
        if (updated == 0) {
            throw ApiException.unprocessable("FEE_NOT_CONFIGURABLE", "Loại giao dịch này không thu phí.");
        }
    }
}
