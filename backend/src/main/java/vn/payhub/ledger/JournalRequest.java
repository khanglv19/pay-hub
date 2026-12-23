package vn.payhub.ledger;

import java.util.ArrayList;
import java.util.List;

import vn.payhub.shared.Money;

/** Một bút toán. Không tạo được bút toán có tổng Nợ khác tổng Có. */
public record JournalRequest(String reference, String kind, List<Line> lines) {

    public enum Side {
        DEBIT("D"), CREDIT("C");

        private final String dbValue;

        Side(String dbValue) {
            this.dbValue = dbValue;
        }

        public String dbValue() {
            return dbValue;
        }
    }

    public record Line(AccountRef account, Side side, Money amount) {

        public Line {
            if (!amount.isPositive()) {
                throw new IllegalArgumentException("Mỗi dòng bút toán phải có số tiền lớn hơn 0");
            }
        }
    }

    public JournalRequest {
        lines = List.copyOf(lines);
        if (lines.size() < 2) {
            throw new IllegalArgumentException("Bút toán phải có ít nhất hai dòng");
        }
        if (total(lines, Side.DEBIT).compareTo(total(lines, Side.CREDIT)) != 0) {
            throw new IllegalArgumentException("Tổng Nợ khác tổng Có ở bút toán " + reference);
        }
    }

    private static Money total(List<Line> lines, Side side) {
        return lines.stream().filter(line -> line.side() == side).map(Line::amount).reduce(Money.ZERO, Money::plus);
    }

    public static Builder of(String reference, String kind) {
        return new Builder(reference, kind);
    }

    public static final class Builder {

        private final String reference;
        private final String kind;
        private final List<Line> lines = new ArrayList<>();

        private Builder(String reference, String kind) {
            this.reference = reference;
            this.kind = kind;
        }

        public Builder debit(AccountRef account, Money amount) {
            lines.add(new Line(account, Side.DEBIT, amount));
            return this;
        }

        public Builder credit(AccountRef account, Money amount) {
            lines.add(new Line(account, Side.CREDIT, amount));
            return this;
        }

        /** Dòng phí: miễn phí thì không ghi. */
        public Builder creditIfPositive(AccountRef account, Money amount) {
            return amount.isPositive() ? credit(account, amount) : this;
        }

        public Builder debitIfPositive(AccountRef account, Money amount) {
            return amount.isPositive() ? debit(account, amount) : this;
        }

        public JournalRequest build() {
            return new JournalRequest(reference, kind, lines);
        }
    }
}
