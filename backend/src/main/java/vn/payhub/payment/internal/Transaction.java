package vn.payhub.payment.internal;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;

import vn.payhub.identity.UserInfo;
import vn.payhub.payment.TransactionSucceeded;
import vn.payhub.shared.Money;

/** Tên và số điện thoại được chép lại lúc giao dịch, để biên nhận cũ không đổi theo hồ sơ. */
@Entity
@Table(name = "pm_transactions")
class Transaction {

    enum Type {
        TRANSFER
    }

    enum Status {
        PROCESSING, SUCCEEDED, FAILED, NEEDS_REVIEW
    }

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "pm_transactions_seq")
    @SequenceGenerator(name = "pm_transactions_seq", sequenceName = "pm_transactions_seq")
    private Long id;
    private String reference;
    @Enumerated(EnumType.STRING)
    private Type type;
    @Enumerated(EnumType.STRING)
    private Status status;
    private Long senderId;
    private String senderName;
    private String senderPhone;
    private Long receiverId;
    private String receiverName;
    private String receiverPhone;
    @Column(precision = 19, scale = 0)
    private Money amount;
    @Column(precision = 19, scale = 0)
    private Money fee;
    private String note;
    private Instant createdAt;
    private Instant completedAt;

    protected Transaction() {
    }

    /** Chuyển tiền trong ví ghi xong sổ cái là xong, nên giao dịch sinh ra đã ở trạng thái thành công. */
    static Transaction transfer(String reference, UserInfo sender, UserInfo receiver, Money amount, Money fee,
            String note, Instant now) {
        Transaction transaction = new Transaction();
        transaction.reference = reference;
        transaction.type = Type.TRANSFER;
        transaction.status = Status.SUCCEEDED;
        transaction.senderId = sender.id();
        transaction.senderName = sender.fullName();
        transaction.senderPhone = sender.phone();
        transaction.receiverId = receiver.id();
        transaction.receiverName = receiver.fullName();
        transaction.receiverPhone = receiver.phone();
        transaction.amount = amount;
        transaction.fee = fee;
        transaction.note = note;
        transaction.createdAt = now;
        transaction.completedAt = now;
        return transaction;
    }

    TransactionSucceeded toEvent() {
        return new TransactionSucceeded(reference, senderId, senderName, receiverId, receiverName, amount, fee, note,
                completedAt);
    }

    TransactionView viewedBy(long userId) {
        boolean outgoing = senderId == userId;
        return new TransactionView(reference, type, status, outgoing ? "OUT" : "IN",
                outgoing ? receiverName : senderName, outgoing ? receiverPhone : senderPhone,
                amount, outgoing ? fee : Money.ZERO, note, createdAt);
    }

    Long id() {
        return id;
    }
}
