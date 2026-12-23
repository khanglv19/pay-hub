package vn.payhub.payment.internal;

import java.time.Instant;

import vn.payhub.shared.Money;

/** Giao dịch dưới góc nhìn của một người: tiền ra hay tiền vào, với ai. */
record TransactionView(String reference, Transaction.Type type, Transaction.Status status, String direction,
        String counterpartyName, String counterpartyPhone, Money amount, Money fee, String note, Instant createdAt) {
}
