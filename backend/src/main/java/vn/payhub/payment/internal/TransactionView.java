package vn.payhub.payment.internal;

import java.time.Instant;

import vn.payhub.payment.TransactionType;
import vn.payhub.shared.Money;

/** Giao dịch dưới góc nhìn của một người: tiền ra hay tiền vào, với ai. */
record TransactionView(String reference, TransactionType type, Transaction.Status status, String direction,
        String counterpartyName, String counterpartyAccount, Money amount, Money fee, String note,
        String failureReason, Instant createdAt) {
}
