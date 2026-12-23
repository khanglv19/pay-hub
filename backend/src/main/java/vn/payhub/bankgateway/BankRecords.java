package vn.payhub.bankgateway;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import vn.payhub.shared.Money;

/** Phần dành cho đối soát. */
public interface BankRecords {

    record OrderRecord(String reference, BankOrder.Kind kind, Money amount, Status status, Instant completedAt) {
    }

    enum Status {
        PENDING, SUCCEEDED, FAILED, NEEDS_REVIEW
    }

    /** Các dòng CSV nguyên văn, không gồm dòng tiêu đề. */
    List<String> downloadStatement(LocalDate date);

    Money escrowBalance();

    Optional<OrderRecord> find(String reference);

    /** Sao kê cho thấy ngân hàng đã làm lệnh này: chốt thành công nếu PayHub còn chờ. */
    void settleSucceeded(String reference);

    void markReconciled(String reference);

    /** Lệnh thành công trước thời điểm này mà chưa thấy trên sao kê nào. */
    List<OrderRecord> unreconciledBefore(Instant until);
}
