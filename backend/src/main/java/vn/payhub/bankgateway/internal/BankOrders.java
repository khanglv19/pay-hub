package vn.payhub.bankgateway.internal;

import java.sql.Types;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import vn.payhub.bankgateway.BankGateway;
import vn.payhub.bankgateway.BankOrder;
import vn.payhub.bankgateway.BankOrderCompleted;
import vn.payhub.bankgateway.BankOrderStuck;
import vn.payhub.bankgateway.BankRecords;
import vn.payhub.bankgateway.LinkedAccount;
import vn.payhub.shared.ApiException;
import vn.payhub.shared.Money;
import vn.payhub.shared.PayHubProperties;

/**
 * Sổ lệnh gửi ngân hàng. Webhook, hỏi lại và đối soát đều chốt lệnh qua {@link #complete}, nơi dòng lệnh bị khóa và
 * lệnh đã chốt thì không đổi nữa.
 */
@Service
class BankOrders implements BankGateway, BankRecords {

    record DueOrder(String reference, BankOrder.Kind kind, long linkedAccountId, Money amount, int attempts,
            Instant createdAt) {
    }

    private static final Duration MAX_BACKOFF = Duration.ofMinutes(5);
    private static final Duration REVIEW_BACKOFF = Duration.ofHours(1);
    private static final int BATCH = 20;
    private static final RowMapper<OrderRecord> ORDER = (rs, row) -> new OrderRecord(rs.getString("reference"),
            BankOrder.Kind.valueOf(rs.getString("kind")), new Money(rs.getBigDecimal("amount")),
            Status.valueOf(rs.getString("status")), instant(rs.getObject("completed_at", OffsetDateTime.class)));

    private final JdbcClient jdbc;
    private final LinkedAccounts linkedAccounts;
    private final BankClient bank;
    private final ApplicationEventPublisher events;
    private final PayHubProperties properties;
    private final Clock clock;

    BankOrders(JdbcClient jdbc, LinkedAccounts linkedAccounts, BankClient bank, ApplicationEventPublisher events,
            PayHubProperties properties, Clock clock) {
        this.jdbc = jdbc;
        this.linkedAccounts = linkedAccounts;
        this.bank = bank;
        this.events = events;
        this.properties = properties;
        this.clock = clock;
    }

    @Override
    public Optional<LinkedAccount> linkedAccount(long userId) {
        return linkedAccounts.find(userId);
    }

    @Override
    @Transactional
    public void provisionLink(long userId, String bankCode, String accountNo, String linkToken) {
        String bankName = switch (bankCode) {
            case "SONGHONG" -> "Ngân hàng Sông Hồng";
            case "CUULONG" -> "Ngân hàng Cửu Long";
            case "TRUONGSON" -> "Ngân hàng Trường Sơn";
            default -> bankCode;
        };
        linkedAccounts.provision(userId, bankCode, bankName, accountNo, linkToken);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void submit(BankOrder order) {
        LinkedAccount account = linkedAccounts.find(order.userId())
                .orElseThrow(() -> ApiException.conflict("BANK_NOT_LINKED", "Bạn chưa liên kết ngân hàng."));
        jdbc.sql("""
                INSERT INTO bk_requests
                  (reference, kind, user_id, linked_account_id, amount, next_attempt_at, created_at)
                VALUES (:reference, :kind, :userId, :accountId, :amount, :now, :now)""")
                .param("reference", order.reference())
                .param("kind", order.kind().name())
                .param("userId", order.userId())
                .param("accountId", account.id())
                .param("amount", order.amount().value())
                .param("now", now(), Types.TIMESTAMP_WITH_TIMEZONE)
                .update();
    }

    /**
     * Lấy các lệnh đến hạn và hẹn luôn lần thử sau, rồi commit. SKIP LOCKED cho phép nhiều bản backend cùng lấy việc mà
     * không trùng nhau và không ai phải giữ khóa trong lúc chờ mạng.
     */
    @Transactional
    List<DueOrder> takeDue() {
        List<DueOrder> due = jdbc.sql("""
                SELECT reference, kind, linked_account_id, amount, attempts, created_at FROM bk_requests
                WHERE status IN ('PENDING', 'NEEDS_REVIEW') AND next_attempt_at <= :now
                FOR UPDATE SKIP LOCKED""")
                .param("now", now(), Types.TIMESTAMP_WITH_TIMEZONE)
                .withFetchSize(BATCH)
                .withMaxRows(BATCH)
                .query((rs, row) -> new DueOrder(rs.getString("reference"),
                        BankOrder.Kind.valueOf(rs.getString("kind")), rs.getLong("linked_account_id"),
                        new Money(rs.getBigDecimal("amount")), rs.getInt("attempts"),
                        instant(rs.getObject("created_at", OffsetDateTime.class))))
                .list();
        due.forEach(this::scheduleNext);
        return due;
    }

    private void scheduleNext(DueOrder order) {
        boolean stuck = clock.instant().isAfter(order.createdAt().plus(properties.bank().reviewAfter()));
        Duration wait = stuck ? REVIEW_BACKOFF : backoff(order.attempts());
        jdbc.sql("UPDATE bk_requests SET attempts = attempts + 1, next_attempt_at = :next WHERE reference = :reference")
                .param("next", clock.instant().plus(wait).atOffset(ZoneOffset.UTC), Types.TIMESTAMP_WITH_TIMEZONE)
                .param("reference", order.reference())
                .update();
        if (stuck && jdbc.sql("""
                UPDATE bk_requests SET status = 'NEEDS_REVIEW' WHERE reference = :reference AND status = 'PENDING'""")
                .param("reference", order.reference()).update() == 1) {
            events.publishEvent(new BankOrderStuck(order.reference()));
        }
    }

    static Duration backoff(int attempts) {
        Duration wait = Duration.ofSeconds(5L << Math.min(attempts, 10));
        return wait.compareTo(MAX_BACKOFF) > 0 ? MAX_BACKOFF : wait;
    }

    /** @return false nếu lệnh không có hoặc đã chốt từ trước */
    @Transactional
    boolean complete(String reference, boolean succeeded, String reason) {
        String status = jdbc.sql("SELECT status FROM bk_requests WHERE reference = :reference FOR UPDATE")
                .param("reference", reference).query(String.class).optional().orElse(null);
        if (status == null || Status.valueOf(status) == Status.SUCCEEDED || Status.valueOf(status) == Status.FAILED) {
            return false;
        }
        jdbc.sql("""
                UPDATE bk_requests SET status = :status, reason = :reason, completed_at = :now
                WHERE reference = :reference""")
                .param("status", (succeeded ? Status.SUCCEEDED : Status.FAILED).name())
                .param("reason", reason, Types.VARCHAR)
                .param("now", now(), Types.TIMESTAMP_WITH_TIMEZONE)
                .param("reference", reference)
                .update();
        events.publishEvent(new BankOrderCompleted(reference, succeeded, reason));
        return true;
    }

    @Override
    public List<String> downloadStatement(LocalDate date) {
        return bank.statement(date);
    }

    @Override
    public Money escrowBalance() {
        return bank.escrowBalance();
    }

    @Override
    public Optional<OrderRecord> find(String reference) {
        return jdbc.sql("SELECT reference, kind, amount, status, completed_at FROM bk_requests WHERE reference = :reference")
                .param("reference", reference).query(ORDER).optional();
    }

    @Override
    @Transactional
    public void settleSucceeded(String reference) {
        complete(reference, true, null);
    }

    @Override
    @Transactional
    public void markReconciled(String reference) {
        jdbc.sql("UPDATE bk_requests SET reconciled_at = :now WHERE reference = :reference AND reconciled_at IS NULL")
                .param("now", now(), Types.TIMESTAMP_WITH_TIMEZONE)
                .param("reference", reference)
                .update();
    }

    @Override
    public List<OrderRecord> unreconciledBefore(Instant until) {
        return jdbc.sql("""
                SELECT reference, kind, amount, status, completed_at FROM bk_requests
                WHERE status = 'SUCCEEDED' AND reconciled_at IS NULL AND completed_at < :until""")
                .param("until", until.atOffset(ZoneOffset.UTC), Types.TIMESTAMP_WITH_TIMEZONE)
                .query(ORDER)
                .list();
    }

    private OffsetDateTime now() {
        return clock.instant().atOffset(ZoneOffset.UTC);
    }

    private static Instant instant(OffsetDateTime time) {
        return time == null ? null : time.toInstant();
    }
}
