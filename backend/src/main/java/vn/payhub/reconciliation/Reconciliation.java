package vn.payhub.reconciliation;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import vn.payhub.shared.Money;

public interface Reconciliation {

    /** @param bankBalance số dư thật ở tài khoản đảm bảo, không được nhỏ hơn {@code walletTotal} */
    record Run(long id, LocalDate statementDate, String status, Instant startedAt, Instant finishedAt,
            Integer lineCount, Integer matchedCount, Integer autoSettledCount, Integer mismatchCount,
            Integer unbalancedJournals, Integer driftedWallets, Money bankBalance, Money walletTotal) {
    }

    record Mismatch(long id, LocalDate statementDate, String reference, Kind kind, Status status, Money bankAmount,
            Money payhubAmount, Instant createdAt, Instant resolvedAt, String resolution) {
    }

    enum Kind {
        /** Ngân hàng có, PayHub không có hoặc đã ghi thất bại. */
        BANK_ONLY,
        /** PayHub thành công nhưng sao kê không có. */
        PAYHUB_ONLY,
        AMOUNT_DIFF,
        DUPLICATE_LINE
    }

    enum Status {
        /** Giao dịch sát nửa đêm có thể nằm ở sao kê hôm sau, chờ thêm một ngày. */
        WAITING, OPEN, RESOLVED
    }

    /** Đối soát một ngày đã qua. Chạy lại cùng ngày không tạo sai lệch trùng. */
    Run reconcile(LocalDate date);

    List<Run> latestRuns(int limit);

    /** Sai lệch chưa xử lý xếp trước. */
    List<Mismatch> mismatches(int limit);

    int openMismatches();

    void resolve(long mismatchId, String resolution);
}
