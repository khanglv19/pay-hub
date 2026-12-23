package vn.payhub.backoffice.internal;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Objects;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vn.payhub.identity.UserDirectory;
import vn.payhub.identity.UserInfo;
import vn.payhub.payment.PaymentOperations;
import vn.payhub.shared.ApiException;
import vn.payhub.shared.EmailSender;

/** Khách báo sự cố về một giao dịch của mình, nhân viên trả lời. */
@Service
class Disputes {

    record Dispute(long id, long userId, String transactionRef, String message, String status, String answer,
            Instant createdAt, Instant answeredAt, String answeredBy) {
    }

    private static final String SELECT = """
            SELECT d.id, d.user_id, d.transaction_ref, d.message, d.status, d.answer, d.created_at, d.answered_at,
              s.full_name AS answered_by
            FROM bo_disputes d LEFT JOIN bo_staff s ON s.id = d.answered_by\s""";

    private final JdbcClient jdbc;
    private final PaymentOperations payments;
    private final UserDirectory users;
    private final EmailSender emailSender;
    private final AuditLog audit;
    private final Clock clock;

    Disputes(JdbcClient jdbc, PaymentOperations payments, UserDirectory users, EmailSender emailSender, AuditLog audit,
            Clock clock) {
        this.jdbc = jdbc;
        this.payments = payments;
        this.users = users;
        this.emailSender = emailSender;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional
    void open(long userId, String reference, String message) {
        payments.find(reference)
                .filter(found -> Objects.equals(found.senderId(), userId) || Objects.equals(found.receiverId(), userId))
                .orElseThrow(() -> ApiException.notFound("TRANSACTION_NOT_FOUND", "Không tìm thấy giao dịch."));
        try {
            jdbc.sql("""
                    INSERT INTO bo_disputes (id, user_id, transaction_ref, message, created_at)
                    VALUES (bo_disputes_seq.NEXTVAL, :userId, :reference, :message, :now)""")
                    .param("userId", userId)
                    .param("reference", reference)
                    .param("message", message.strip())
                    .param("now", now(), Types.TIMESTAMP_WITH_TIMEZONE)
                    .update();
        } catch (DuplicateKeyException e) {
            throw ApiException.conflict("DISPUTE_OPEN", "Bạn đã báo sự cố này, PayHub đang kiểm tra.");
        }
    }

    List<Dispute> of(long userId, String reference) {
        return jdbc.sql(SELECT + "WHERE d.user_id = :userId AND d.transaction_ref = :reference ORDER BY d.id DESC")
                .param("userId", userId)
                .param("reference", reference)
                .query(Disputes::toDispute)
                .list();
    }

    List<Dispute> latest(int limit) {
        return jdbc.sql(SELECT + """
                ORDER BY CASE d.status WHEN 'OPEN' THEN 0 ELSE 1 END, d.id DESC FETCH FIRST :limit ROWS ONLY""")
                .param("limit", limit)
                .query(Disputes::toDispute)
                .list();
    }

    @Transactional
    void answer(long staffId, long disputeId, String answer) {
        int updated = jdbc.sql("""
                UPDATE bo_disputes SET status = 'ANSWERED', answer = :answer, answered_by = :staffId, answered_at = :now
                WHERE id = :id AND status = 'OPEN'""")
                .param("answer", answer.strip())
                .param("staffId", staffId)
                .param("now", now(), Types.TIMESTAMP_WITH_TIMEZONE)
                .param("id", disputeId)
                .update();
        if (updated == 0) {
            throw ApiException.conflict("DISPUTE_CLOSED", "Yêu cầu này đã được trả lời.");
        }
        Dispute dispute = jdbc.sql(SELECT + "WHERE d.id = :id").param("id", disputeId).query(Disputes::toDispute).single();
        audit.record(staffId, "ANSWER_DISPUTE", dispute.transactionRef(), answer.strip());
        UserInfo user = users.get(dispute.userId());
        emailSender.sendAfterCommit(user.email(), "PayHub trả lời về giao dịch " + dispute.transactionRef(), """
                Bạn đã hỏi: %s

                PayHub trả lời: %s
                """.formatted(dispute.message(), dispute.answer()));
    }

    int openCount() {
        return jdbc.sql("SELECT COUNT(*) FROM bo_disputes WHERE status = 'OPEN'").query(Integer.class).single();
    }

    private static Dispute toDispute(ResultSet rs, int row) throws SQLException {
        OffsetDateTime answeredAt = rs.getObject("answered_at", OffsetDateTime.class);
        return new Dispute(rs.getLong("id"), rs.getLong("user_id"), rs.getString("transaction_ref"),
                rs.getString("message"), rs.getString("status"), rs.getString("answer"),
                rs.getObject("created_at", OffsetDateTime.class).toInstant(),
                answeredAt == null ? null : answeredAt.toInstant(), rs.getString("answered_by"));
    }

    private OffsetDateTime now() {
        return clock.instant().atOffset(ZoneOffset.UTC);
    }
}
