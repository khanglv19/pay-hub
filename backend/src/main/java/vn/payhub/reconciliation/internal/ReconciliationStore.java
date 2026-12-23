package vn.payhub.reconciliation.internal;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import vn.payhub.ledger.LedgerAudit;
import vn.payhub.reconciliation.Reconciliation.Kind;
import vn.payhub.reconciliation.Reconciliation.Mismatch;
import vn.payhub.reconciliation.Reconciliation.Run;
import vn.payhub.reconciliation.Reconciliation.Status;
import vn.payhub.reconciliation.internal.ReconciliationService.Outcome;
import vn.payhub.shared.Money;

@Repository
class ReconciliationStore {

    private static final String RUNS = """
            SELECT id, statement_date, status, started_at, finished_at, line_count, matched_count, auto_settled_count,
              mismatch_count, unbalanced_journals, drifted_wallets, bank_balance, wallet_total
            FROM rc_runs\s""";

    private final JdbcClient jdbc;
    private final Clock clock;

    ReconciliationStore(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    boolean isDone(LocalDate date) {
        return jdbc.sql("SELECT COUNT(*) FROM rc_runs WHERE statement_date = :day AND status = 'DONE'")
                .param("day", Date.valueOf(date), Types.DATE).query(Integer.class).single() > 0;
    }

    /** @throws DuplicateKeyException nếu ngày này đang được đối soát */
    @Transactional
    long start(LocalDate date) {
        // Lần chạy bị cắt ngang vì backend tắt thì không được chặn mãi.
        jdbc.sql("UPDATE rc_runs SET status = 'FAILED' WHERE status = 'RUNNING' AND started_at < :stale")
                .param("stale", clock.instant().minusSeconds(3600).atOffset(ZoneOffset.UTC),
                        Types.TIMESTAMP_WITH_TIMEZONE)
                .update();
        GeneratedKeyHolder key = new GeneratedKeyHolder();
        jdbc.sql("""
                INSERT INTO rc_runs (id, statement_date, status, started_at)
                VALUES (rc_runs_seq.NEXTVAL, :day, 'RUNNING', :now)""")
                .param("day", Date.valueOf(date), Types.DATE)
                .param("now", now(), Types.TIMESTAMP_WITH_TIMEZONE)
                .update(key, "ID");
        return key.getKeyAs(BigDecimal.class).longValueExact();
    }

    void saveLine(long runId, int lineNo, String raw, Outcome outcome) {
        jdbc.sql("INSERT INTO rc_statement_lines (run_id, line_no, content, outcome) VALUES (:runId, :lineNo, :content, :outcome)")
                .param("runId", runId)
                .param("lineNo", lineNo)
                .param("content", raw.length() > 500 ? raw.substring(0, 500) : raw)
                .param("outcome", outcome.name())
                .update();
    }

    void finish(long runId, int lines, int matched, int autoSettled, int mismatches, LedgerAudit.Health health,
            Money bankBalance) {
        jdbc.sql("""
                UPDATE rc_runs SET status = 'DONE', finished_at = :now, line_count = :lines, matched_count = :matched,
                  auto_settled_count = :autoSettled, mismatch_count = :mismatches, unbalanced_journals = :unbalanced,
                  drifted_wallets = :drifted, bank_balance = :bankBalance, wallet_total = :walletTotal
                WHERE id = :id""")
                .param("now", now(), Types.TIMESTAMP_WITH_TIMEZONE)
                .param("lines", lines)
                .param("matched", matched)
                .param("autoSettled", autoSettled)
                .param("mismatches", mismatches)
                .param("unbalanced", health.unbalancedJournals())
                .param("drifted", health.driftedWallets())
                .param("bankBalance", bankBalance.value())
                .param("walletTotal", health.walletTotal().value())
                .param("id", runId)
                .update();
    }

    void fail(long runId) {
        jdbc.sql("UPDATE rc_runs SET status = 'FAILED', finished_at = :now WHERE id = :id")
                .param("now", now(), Types.TIMESTAMP_WITH_TIMEZONE)
                .param("id", runId)
                .update();
    }

    /** @return false nếu sai lệch này đã được ghi từ lần đối soát trước */
    boolean addMismatch(long runId, String reference, Kind kind, Status status, Money bankAmount, Money payhubAmount) {
        boolean known = jdbc.sql("SELECT COUNT(*) FROM rc_mismatches WHERE reference = :reference AND kind = :kind")
                .param("reference", reference).param("kind", kind.name()).query(Integer.class).single() > 0;
        if (known) {
            if (status == Status.OPEN) {
                jdbc.sql("""
                        UPDATE rc_mismatches SET status = 'OPEN'
                        WHERE reference = :reference AND kind = :kind AND status = 'WAITING'""")
                        .param("reference", reference).param("kind", kind.name()).update();
            }
            return false;
        }
        jdbc.sql("""
                INSERT INTO rc_mismatches
                  (id, run_id, reference, kind, status, bank_amount, payhub_amount, created_at)
                VALUES (rc_mismatches_seq.NEXTVAL, :runId, :reference, :kind, :status, :bankAmount, :payhubAmount, :now)""")
                .param("runId", runId)
                .param("reference", reference)
                .param("kind", kind.name())
                .param("status", status.name())
                .param("bankAmount", bankAmount == null ? null : bankAmount.value(), Types.NUMERIC)
                .param("payhubAmount", payhubAmount == null ? null : payhubAmount.value(), Types.NUMERIC)
                .param("now", now(), Types.TIMESTAMP_WITH_TIMEZONE)
                .update();
        return true;
    }

    boolean hasAmountDiff(String reference) {
        return jdbc.sql("SELECT COUNT(*) FROM rc_mismatches WHERE reference = :reference AND kind = 'AMOUNT_DIFF'")
                .param("reference", reference).query(Integer.class).single() > 0;
    }

    /** Giao dịch vắng mặt hôm trước đã xuất hiện ở sao kê này. */
    void foundOnStatement(String reference) {
        jdbc.sql("""
                UPDATE rc_mismatches SET status = 'RESOLVED', resolved_at = :now, resolution = 'Có trên sao kê sau'
                WHERE reference = :reference AND kind = 'PAYHUB_ONLY' AND status <> 'RESOLVED'""")
                .param("now", now(), Types.TIMESTAMP_WITH_TIMEZONE)
                .param("reference", reference)
                .update();
    }

    int openMismatches() {
        return jdbc.sql("SELECT COUNT(*) FROM rc_mismatches WHERE status = 'OPEN'").query(Integer.class).single();
    }

    boolean resolve(long id, String resolution) {
        return jdbc.sql("""
                UPDATE rc_mismatches SET status = 'RESOLVED', resolved_at = :now, resolution = :resolution
                WHERE id = :id AND status <> 'RESOLVED'""")
                .param("now", now(), Types.TIMESTAMP_WITH_TIMEZONE)
                .param("resolution", resolution)
                .param("id", id)
                .update() == 1;
    }

    Run run(long id) {
        return jdbc.sql(RUNS + "WHERE id = :id").param("id", id).query(ReconciliationStore::toRun).single();
    }

    List<Run> latestRuns(int limit) {
        return jdbc.sql(RUNS + "ORDER BY id DESC FETCH FIRST :limit ROWS ONLY").param("limit", limit)
                .query(ReconciliationStore::toRun).list();
    }

    List<Mismatch> mismatches(int limit) {
        return jdbc.sql("""
                SELECT m.id, r.statement_date, m.reference, m.kind, m.status, m.bank_amount, m.payhub_amount,
                  m.created_at, m.resolved_at, m.resolution
                FROM rc_mismatches m JOIN rc_runs r ON r.id = m.run_id
                ORDER BY CASE m.status WHEN 'OPEN' THEN 0 WHEN 'WAITING' THEN 1 ELSE 2 END, m.id DESC
                FETCH FIRST :limit ROWS ONLY""")
                .param("limit", limit)
                .query((rs, row) -> new Mismatch(rs.getLong("id"), rs.getDate("statement_date").toLocalDate(),
                        rs.getString("reference"), Kind.valueOf(rs.getString("kind")),
                        Status.valueOf(rs.getString("status")), money(rs, "bank_amount"), money(rs, "payhub_amount"),
                        instant(rs, "created_at"), instant(rs, "resolved_at"), rs.getString("resolution")))
                .list();
    }

    private static Run toRun(ResultSet rs, int row) throws SQLException {
        return new Run(rs.getLong("id"), rs.getDate("statement_date").toLocalDate(), rs.getString("status"),
                instant(rs, "started_at"), instant(rs, "finished_at"), integer(rs, "line_count"),
                integer(rs, "matched_count"), integer(rs, "auto_settled_count"), integer(rs, "mismatch_count"),
                integer(rs, "unbalanced_journals"), integer(rs, "drifted_wallets"), money(rs, "bank_balance"),
                money(rs, "wallet_total"));
    }

    private static Integer integer(ResultSet rs, String column) throws SQLException {
        int value = rs.getInt(column);
        return rs.wasNull() ? null : value;
    }

    private static Money money(ResultSet rs, String column) throws SQLException {
        BigDecimal value = rs.getBigDecimal(column);
        return value == null ? null : new Money(value);
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        OffsetDateTime value = rs.getObject(column, OffsetDateTime.class);
        return value == null ? null : value.toInstant();
    }

    private OffsetDateTime now() {
        return clock.instant().atOffset(ZoneOffset.UTC);
    }
}
