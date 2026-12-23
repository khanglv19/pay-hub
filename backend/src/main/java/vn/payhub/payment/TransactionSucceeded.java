package vn.payhub.payment;

import java.time.Instant;

import vn.payhub.shared.Money;

/** Bên nào là ngân hàng thì không có id, tên là tên ngân hàng. */
public record TransactionSucceeded(String reference, TransactionType type, Long senderId, String senderName,
        Long receiverId, String receiverName, Money amount, Money fee, String note, Instant completedAt) {
}
