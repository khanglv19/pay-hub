package vn.payhub.payment;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import vn.payhub.ledger.AccountRef.SystemAccount;
import vn.payhub.shared.Money;

/** Phần dành cho nhân viên vận hành. */
public interface PaymentOperations {

    record TransactionRecord(long id, String reference, TransactionType type, String status, Long senderId,
            String senderName, String senderAccount, Long receiverId, String receiverName, String receiverAccount,
            Money amount, Money fee, String note, String failureReason, String originalRef, String refundedRef,
            Instant createdAt, Instant completedAt) {
    }

    /** Điều kiện null thì bỏ qua. {@code text} là mã giao dịch hoặc số điện thoại. */
    record Filter(String text, TransactionType type, String status, Long userId, Long before, int limit) {
    }

    record DayTotal(LocalDate day, int count, Money amount) {
    }

    /** @param rateBps phần vạn: 100 là 1% */
    record FeeRule(TransactionType type, Money fixedFee, int rateBps) {
    }

    List<TransactionRecord> search(Filter filter);

    Optional<TransactionRecord> find(String reference);

    /** Giao dịch thành công của từng ngày, giờ Việt Nam, kể cả ngày không có giao dịch. */
    List<DayTotal> dailyTotals(int days);

    int countByStatus(String status);

    List<FeeRule> feeRules();

    void changeFee(FeeRule rule);

    /**
     * Cộng hoặc trừ ví theo phiếu điều chỉnh đã duyệt, trong transaction của bên gọi.
     *
     * @param counterpart tài khoản hệ thống ở vế còn lại của bút toán
     * @return mã giao dịch
     */
    String adjust(long userId, boolean credit, Money amount, SystemAccount counterpart, String reason);
}
