package vn.payhub.ledger;

public sealed interface AccountRef {

    String code();

    static AccountRef wallet(long userId) {
        return new Wallet(userId);
    }

    record Wallet(long userId) implements AccountRef {

        @Override
        public String code() {
            return "WALLET:" + userId;
        }
    }

    enum SystemAccount implements AccountRef {
        /** Tiền thật của khách đang nằm ở ngân hàng. */
        BANK_ESCROW,
        /** Tiền đã giữ, chờ ngân hàng báo kết quả rút. */
        PAYOUT_CLEARING,
        FEE_REVENUE;

        @Override
        public String code() {
            return name();
        }
    }
}
