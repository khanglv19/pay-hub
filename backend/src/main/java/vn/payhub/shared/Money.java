package vn.payhub.shared;

import java.math.BigDecimal;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/** Số tiền VND, luôn là số nguyên đồng. Dùng BigDecimal, không bao giờ dùng double. */
public record Money(@JsonValue BigDecimal value) implements Comparable<Money> {

    public static final Money ZERO = new Money(BigDecimal.ZERO);

    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public Money {
        try {
            value = value.setScale(0);
        } catch (ArithmeticException e) {
            throw new IllegalArgumentException("Số tiền phải là số nguyên đồng");
        }
        if (value.precision() > 19) {
            throw new IllegalArgumentException("Số tiền quá lớn");
        }
    }

    public static Money of(long amount) {
        return new Money(BigDecimal.valueOf(amount));
    }

    public Money plus(Money other) {
        return new Money(value.add(other.value));
    }

    public Money minus(Money other) {
        return new Money(value.subtract(other.value));
    }

    public boolean isPositive() {
        return value.signum() > 0;
    }

    public boolean isNegative() {
        return value.signum() < 0;
    }

    @Override
    public int compareTo(Money other) {
        return value.compareTo(other.value);
    }

    @Override
    public String toString() {
        return value.toPlainString();
    }
}
