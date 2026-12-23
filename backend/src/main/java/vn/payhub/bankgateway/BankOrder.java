package vn.payhub.bankgateway;

import vn.payhub.shared.Money;

/** @param reference mã cố định của giao dịch; gửi lại bao nhiêu lần ngân hàng cũng chỉ xử lý một lần */
public record BankOrder(String reference, Kind kind, long userId, Money amount) {

    public enum Kind {
        /** Ngân hàng trừ tài khoản của khách. */
        TOP_UP("DEBIT"),
        /** Ngân hàng ghi có tài khoản của khách. */
        WITHDRAWAL("CREDIT");

        private final String bankKind;

        Kind(String bankKind) {
            this.bankKind = bankKind;
        }

        public String bankKind() {
            return bankKind;
        }
    }
}
