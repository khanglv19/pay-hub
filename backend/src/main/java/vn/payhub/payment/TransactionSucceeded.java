package vn.payhub.payment;

import java.time.Instant;

import vn.payhub.shared.Money;

public record TransactionSucceeded(String reference, long senderId, String senderName, long receiverId,
        String receiverName, Money amount, Money fee, String note, Instant completedAt) {
}
