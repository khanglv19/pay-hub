package vn.payhub.backoffice.internal;

import java.sql.Types;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vn.payhub.identity.UserDirectory;
import vn.payhub.identity.UserInfo;
import vn.payhub.ledger.AccountRef.SystemAccount;
import vn.payhub.payment.PaymentOperations;
import vn.payhub.reconciliation.Reconciliation;
import vn.payhub.shared.ApiException;
import vn.payhub.shared.Money;
import vn.payhub.shared.PhoneNumber;

/** Phiếu điều chỉnh số dư: một người lập, một kế toán khác duyệt, lúc đó mới ghi sổ. */
@Service
class Adjustments {

    enum Direction {
        CREDIT, DEBIT
    }

    /** Vế còn lại của bút toán. */
    enum Counterpart {
        /** Tiền có thật ở ngân hàng nhưng PayHub chưa ghi, hoặc ngược lại. */
        BANK_ESCROW,
        /** PayHub tự chịu hoặc tự thu. */
        FEE_REVENUE
    }

    record Adjustment(long id, String customerPhone, String customerName, Direction direction, Money amount,
            Counterpart counterpart, String reason, Long mismatchId, String status, long createdBy, String creatorName,
            Instant createdAt, String deciderName, Instant decidedAt, String transactionRef) {
    }

    record NewAdjustment(String phone, Direction direction, Money amount, Counterpart counterpart, String reason,
            Long mismatchId) {
    }

    private record Pending(long userId, String direction, Money amount, String counterpart, String reason,
            Long mismatchId, String status, long createdBy) {
    }

    private final JdbcClient jdbc;
    private final UserDirectory users;
    private final PaymentOperations payments;
    private final Reconciliation reconciliation;
    private final AuditLog audit;
    private final Clock clock;

    Adjustments(JdbcClient jdbc, UserDirectory users, PaymentOperations payments, Reconciliation reconciliation,
            AuditLog audit, Clock clock) {
        this.jdbc = jdbc;
        this.users = users;
        this.payments = payments;
        this.reconciliation = reconciliation;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional
    void create(long staffId, NewAdjustment request) {
        if (!request.amount().isPositive()) {
            throw ApiException.unprocessable("AMOUNT_TOO_SMALL", "Số tiền phải lớn hơn 0.");
        }
        UserInfo user = users.findActiveByPhone(PhoneNumber.normalize(request.phone()))
                .orElseThrow(() -> ApiException.notFound("RECIPIENT_NOT_FOUND", "Số điện thoại này chưa có ví PayHub."));
        jdbc.sql("""
                INSERT INTO bo_adjustments
                  (id, user_id, direction, amount, counterpart, reason, mismatch_id, created_by, created_at)
                VALUES (bo_adjustments_seq.NEXTVAL, :userId, :direction, :amount, :counterpart, :reason, :mismatchId,
                  :staffId, :now)""")
                .param("userId", user.id())
                .param("direction", request.direction().name())
                .param("amount", request.amount().value())
                .param("counterpart", request.counterpart().name())
                .param("reason", request.reason().strip())
                .param("mismatchId", request.mismatchId(), Types.NUMERIC)
                .param("staffId", staffId)
                .param("now", now(), Types.TIMESTAMP_WITH_TIMEZONE)
                .update();
        audit.record(staffId, "CREATE_ADJUSTMENT", user.phone(),
                (request.direction() == Direction.CREDIT ? "Cộng " : "Trừ ") + request.amount().display() + ": "
                        + request.reason().strip());
    }

    /** Khóa dòng phiếu trước: hai kế toán cùng bấm duyệt thì chỉ một người thành công, tiền chỉ đi một lần. */
    @Transactional
    void decide(long staffId, long adjustmentId, boolean approve) {
        Pending adjustment = jdbc.sql("""
                SELECT user_id, direction, amount, counterpart, reason, mismatch_id, status, created_by
                FROM bo_adjustments WHERE id = :id FOR UPDATE""")
                .param("id", adjustmentId)
                .query((rs, row) -> new Pending(rs.getLong("user_id"), rs.getString("direction"),
                        new Money(rs.getBigDecimal("amount")), rs.getString("counterpart"), rs.getString("reason"),
                        rs.getObject("mismatch_id", Long.class), rs.getString("status"), rs.getLong("created_by")))
                .optional()
                .orElseThrow(() -> ApiException.notFound("ADJUSTMENT_NOT_FOUND", "Không tìm thấy phiếu này."));
        if (!"PENDING".equals(adjustment.status())) {
            throw ApiException.conflict("ALREADY_DECIDED", "Phiếu này đã được xử lý.");
        }
        if (adjustment.createdBy() == staffId) {
            throw ApiException.forbidden("SAME_PERSON", "Người lập phiếu không được tự duyệt.");
        }
        String reference = null;
        if (approve) {
            reference = payments.adjust(adjustment.userId(), adjustment.direction().equals("CREDIT"),
                    adjustment.amount(), SystemAccount.valueOf(adjustment.counterpart()), adjustment.reason());
            if (adjustment.mismatchId() != null) {
                reconciliation.resolve(adjustment.mismatchId(), "Điều chỉnh " + reference);
            }
        }
        jdbc.sql("""
                UPDATE bo_adjustments SET status = :status, decided_by = :staffId, decided_at = :now,
                  transaction_ref = :reference
                WHERE id = :id""")
                .param("status", approve ? "APPROVED" : "REJECTED")
                .param("staffId", staffId)
                .param("now", now(), Types.TIMESTAMP_WITH_TIMEZONE)
                .param("reference", reference, Types.VARCHAR)
                .param("id", adjustmentId)
                .update();
        audit.record(staffId, approve ? "APPROVE_ADJUSTMENT" : "REJECT_ADJUSTMENT", "Phiếu " + adjustmentId, reference);
    }

    List<Adjustment> latest(int limit) {
        return jdbc.sql("""
                SELECT a.id, a.user_id, a.direction, a.amount, a.counterpart, a.reason, a.mismatch_id, a.status,
                  a.created_by, c.full_name AS creator_name, a.created_at, d.full_name AS decider_name, a.decided_at,
                  a.transaction_ref
                FROM bo_adjustments a
                JOIN bo_staff c ON c.id = a.created_by
                LEFT JOIN bo_staff d ON d.id = a.decided_by
                ORDER BY CASE a.status WHEN 'PENDING' THEN 0 ELSE 1 END, a.id DESC FETCH FIRST :limit ROWS ONLY""")
                .param("limit", limit)
                .query((rs, row) -> {
                    UserInfo user = users.get(rs.getLong("user_id"));
                    OffsetDateTime decidedAt = rs.getObject("decided_at", OffsetDateTime.class);
                    return new Adjustment(rs.getLong("id"), user.phone(), user.fullName(),
                            Direction.valueOf(rs.getString("direction")), new Money(rs.getBigDecimal("amount")),
                            Counterpart.valueOf(rs.getString("counterpart")), rs.getString("reason"),
                            rs.getObject("mismatch_id", Long.class), rs.getString("status"), rs.getLong("created_by"),
                            rs.getString("creator_name"), rs.getObject("created_at", OffsetDateTime.class).toInstant(),
                            rs.getString("decider_name"), decidedAt == null ? null : decidedAt.toInstant(),
                            rs.getString("transaction_ref"));
                })
                .list();
    }

    int pendingCount() {
        return jdbc.sql("SELECT COUNT(*) FROM bo_adjustments WHERE status = 'PENDING'").query(Integer.class).single();
    }

    private OffsetDateTime now() {
        return clock.instant().atOffset(ZoneOffset.UTC);
    }
}
