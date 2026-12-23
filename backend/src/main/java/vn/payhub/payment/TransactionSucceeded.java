package vn.payhub.payment;

import java.time.Instant;

import vn.payhub.shared.Money;

/**
 * Bên nào là ngân hàng hoặc PayHub thì không có id.
 *
 * @param debited số tiền thực trừ của bên gửi, đã gồm phí nếu bên gửi chịu phí
 * @param credited số tiền thực cộng cho bên nhận, đã trừ phí nếu bên nhận chịu phí
 */
public record TransactionSucceeded(String reference, TransactionType type, Long senderId, String senderName,
        Long receiverId, String receiverName, Money debited, Money credited, String note, Instant completedAt) {
}
