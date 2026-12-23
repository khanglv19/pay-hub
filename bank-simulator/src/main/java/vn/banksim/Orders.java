package vn.banksim;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import vn.banksim.BankProperties.Faults;

/** Lệnh trừ tiền (DEBIT, ví nạp) và lệnh ghi có (CREDIT, ví rút). Mỗi mã tham chiếu chỉ được xử lý một lần. */
@Service
class Orders {

    static final String PROCESSING = "PROCESSING";
    static final String SUCCEEDED = "SUCCEEDED";
    static final String FAILED = "FAILED";

    record Order(String reference, String kind, String accountNo, long amount, String status, String reason,
            OffsetDateTime completedAt) {
    }

    private static final String SELECT =
            "SELECT reference, kind, account_no, amount, status, reason, completed_at FROM orders ";

    private final JdbcClient jdbc;
    private final Accounts accounts;
    private final FaultInjector faults;
    private final TransactionTemplate transaction;

    Orders(JdbcClient jdbc, Accounts accounts, FaultInjector faults, TransactionTemplate transaction) {
        this.jdbc = jdbc;
        this.accounts = accounts;
        this.faults = faults;
        this.transaction = transaction;
    }

    Order accept(String reference, String kind, String linkToken, long amount) {
        String accountNo = accounts.accountOf(linkToken);
        try {
            jdbc.sql("""
                    INSERT INTO orders (reference, kind, account_no, amount, status, process_at)
                    VALUES (?, ?, ?, ?, 'PROCESSING', ?)""")
                    .params(reference, kind, accountNo, amount,
                            Instant.now().plusMillis(faults.current().delayMillis()).atOffset(ZoneOffset.UTC))
                    .update();
        } catch (DuplicateKeyException e) {
            Order existing = find(reference).orElseThrow();
            if (existing.amount() != amount || !existing.kind().equals(kind) || !existing.accountNo().equals(accountNo)) {
                throw new BankException(HttpStatus.CONFLICT, "REFERENCE_REUSED");
            }
            return existing;
        }
        return find(reference).orElseThrow();
    }

    Optional<Order> find(String reference) {
        return jdbc.sql(SELECT + "WHERE reference = ?").param(reference).query(Order.class).optional();
    }

    List<Order> latest(int limit) {
        return jdbc.sql(SELECT + "ORDER BY process_at DESC LIMIT ?").param(limit).query(Order.class).list();
    }

    @Scheduled(fixedDelay = 200)
    void processDue() {
        List<String> due = jdbc.sql("SELECT reference FROM orders WHERE status = 'PROCESSING' AND process_at <= ?")
                .param(Instant.now().atOffset(ZoneOffset.UTC))
                .query(String.class).list();
        due.forEach(reference -> transaction.executeWithoutResult(status -> process(reference)));
    }

    private void process(String reference) {
        // Khóa dòng rồi mới xem trạng thái, để hai lượt xử lý cùng lúc không chuyển tiền hai lần.
        Order order = jdbc.sql(SELECT + "WHERE reference = ? FOR UPDATE").param(reference).query(Order.class).single();
        if (!order.status().equals(PROCESSING)) {
            return;
        }
        boolean debit = order.kind().equals("DEBIT");
        String from = debit ? order.accountNo() : Accounts.ESCROW;
        String to = debit ? Accounts.ESCROW : order.accountNo();
        boolean moved = jdbc.sql("UPDATE accounts SET balance = balance - ? WHERE account_no = ? AND balance >= ?")
                .params(order.amount(), from, order.amount()).update() == 1;
        if (moved) {
            jdbc.sql("UPDATE accounts SET balance = balance + ? WHERE account_no = ?").params(order.amount(), to).update();
        }
        jdbc.sql("UPDATE orders SET status = ?, reason = ?, completed_at = ? WHERE reference = ?")
                .params(moved ? SUCCEEDED : FAILED, moved ? null : "INSUFFICIENT_FUNDS",
                        Instant.now().atOffset(ZoneOffset.UTC), reference)
                .update();
        scheduleWebhook(reference);
    }

    private void scheduleWebhook(String reference) {
        Faults current = faults.current();
        if (FaultInjector.happens(current.lostWebhook())) {
            return;
        }
        String eventId = UUID.randomUUID().toString();
        Instant sendAt = Instant.now().plusSeconds(FaultInjector.happens(current.lateWebhook()) ? 30 : 0);
        int copies = FaultInjector.happens(current.duplicateWebhook()) ? 2 : 1;
        for (int i = 0; i < copies; i++) {
            jdbc.sql("INSERT INTO webhooks (event_id, reference, send_at) VALUES (?, ?, ?)")
                    .params(eventId, reference, sendAt.atOffset(ZoneOffset.UTC))
                    .update();
        }
    }
}
