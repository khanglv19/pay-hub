package vn.payhub.payment;

import java.time.Instant;

import vn.payhub.shared.Money;

/** Lần nạp hoặc rút không thành công. Tiền đã giữ để rút, kể cả phí, đã về lại ví. */
public record TransactionFailed(String reference, TransactionType type, long userId, Money amount, String reason,
        Instant completedAt) {
}
