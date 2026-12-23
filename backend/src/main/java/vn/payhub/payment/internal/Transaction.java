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

import vn.payhub.bankgateway.LinkedAccount;
import vn.payhub.identity.UserInfo;
import vn.payhub.payment.TransactionFailed;
import vn.payhub.payment.TransactionSucceeded;
import vn.payhub.payment.TransactionType;
import vn.payhub.shared.Money;

/** Tên và số điện thoại được chép lại lúc giao dịch, để biên nhận cũ không đổi theo hồ sơ. */
@Entity
@Table(name = "pm_transactions")
class Transaction {

    enum Status {
        PROCESSING, SUCCEEDED, FAILED, NEEDS_REVIEW
    }

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "pm_transactions_seq")
    @SequenceGenerator(name = "pm_transactions_seq", sequenceName = "pm_transactions_seq")
    private Long id;
    private String reference;
    @Enumerated(EnumType.STRING)
    private TransactionType type;
    @Enumerated(EnumType.STRING)
    private Status status;
    private Long senderId;
    private String senderName;
    private String senderAccount;
    private Long receiverId;
    private String receiverName;
    private String receiverAccount;
    @Column(precision = 19, scale = 0)
    private Money amount;
    @Column(precision = 19, scale = 0)
    private Money fee;
    private String note;
    private String failureReason;
    private Instant createdAt;
    private Instant completedAt;

    protected Transaction() {
    }

    private Transaction(String reference, TransactionType type, Money amount, Money fee, Instant now) {
        this.reference = reference;
        this.type = type;
        this.status = Status.PROCESSING;
        this.amount = amount;
        this.fee = fee;
        this.createdAt = now;
    }

    /** Chuyển tiền trong ví ghi xong sổ cái là xong, nên giao dịch sinh ra đã ở trạng thái thành công. */
    static Transaction transfer(String reference, UserInfo sender, UserInfo receiver, Money amount, Money fee,
            String note, Instant now) {
        Transaction transaction = new Transaction(reference, TransactionType.TRANSFER, amount, fee, now);
        transaction.status = Status.SUCCEEDED;
        transaction.senderId = sender.id();
        transaction.senderName = sender.fullName();
        transaction.senderAccount = sender.phone();
        transaction.receiverId = receiver.id();
        transaction.receiverName = receiver.fullName();
        transaction.receiverAccount = receiver.phone();
        transaction.note = note;
        transaction.completedAt = now;
        return transaction;
    }

    static Transaction topUp(String reference, UserInfo user, LinkedAccount bank, Money amount, Money fee, Instant now) {
        Transaction transaction = new Transaction(reference, TransactionType.TOP_UP, amount, fee, now);
        transaction.senderName = bank.bankName();
        transaction.senderAccount = bank.accountMasked();
        transaction.receiverId = user.id();
        transaction.receiverName = user.fullName();
        transaction.receiverAccount = user.phone();
        return transaction;
    }

    static Transaction withdrawal(String reference, UserInfo user, LinkedAccount bank, Money amount, Money fee,
            Instant now) {
        Transaction transaction = new Transaction(reference, TransactionType.WITHDRAWAL, amount, fee, now);
        transaction.senderId = user.id();
        transaction.senderName = user.fullName();
        transaction.senderAccount = user.phone();
        transaction.receiverName = bank.bankName();
        transaction.receiverAccount = bank.accountMasked();
        return transaction;
    }

    boolean settled() {
        return status == Status.SUCCEEDED || status == Status.FAILED;
    }

    void succeed(Instant now) {
        status = Status.SUCCEEDED;
        completedAt = now;
    }

    void fail(String reason, Instant now) {
        status = Status.FAILED;
        failureReason = reason;
        completedAt = now;
    }

    void needsReview() {
        status = Status.NEEDS_REVIEW;
    }

    TransactionSucceeded toEvent() {
        return new TransactionSucceeded(reference, type, senderId, senderName, receiverId, receiverName, amount, fee,
                note, completedAt);
    }

    TransactionFailed toFailedEvent() {
        return new TransactionFailed(reference, type, userId(), amount, failureReason, completedAt);
    }

    /** Khách của lần nạp hoặc rút. */
    long userId() {
        return type == TransactionType.TOP_UP ? receiverId : senderId;
    }

    TransactionView viewedBy(long userId) {
        boolean outgoing = senderId != null && senderId == userId;
        return new TransactionView(reference, type, status, outgoing ? "OUT" : "IN",
                outgoing ? receiverName : senderName, outgoing ? receiverAccount : senderAccount,
                amount, outgoing ? fee : Money.ZERO, note, failureReason, createdAt);
    }

    String reference() {
        return reference;
    }

    TransactionType type() {
        return type;
    }

    Money amount() {
        return amount;
    }

    Money fee() {
        return fee;
    }

    Long id() {
        return id;
    }
}
