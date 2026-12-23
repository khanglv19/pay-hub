package vn.payhub.ledger.internal;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Types;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vn.payhub.ledger.AccountRef.SystemAccount;
import vn.payhub.ledger.LedgerAudit;
import vn.payhub.shared.Money;
import vn.payhub.shared.VietnamTime;

@Service
class JdbcLedgerAudit implements LedgerAudit {

    private record Snapshot(LocalDate balanceDate, BigDecimal balance) {
    }

    private final JdbcClient jdbc;

    JdbcLedgerAudit(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Mỗi con số lấy trong một câu lệnh nên Oracle bảo đảm nó nhất quán dù ví vẫn đang giao dịch. */
    @Override
    @Transactional(readOnly = true)
    public Health check() {
        int unbalanced = jdbc.sql("""
                SELECT COUNT(*) FROM (
                  SELECT journal_id FROM lg_entries GROUP BY journal_id
                  HAVING SUM(CASE side WHEN 'D' THEN amount ELSE -amount END) <> 0)""")
                .query(Integer.class).single();
        int drifted = jdbc.sql("""
                SELECT COUNT(*) FROM lg_accounts a
                LEFT JOIN (
                  SELECT account_id, SUM(CASE side WHEN 'C' THEN amount ELSE -amount END) AS total
                  FROM lg_entries GROUP BY account_id) e ON e.account_id = a.id
                WHERE a.account_type = 'USER_WALLET' AND a.balance <> NVL(e.total, 0)""")
                .query(Integer.class).single();
        return new Health(unbalanced, drifted, walletTotal());
    }

    @Override
    @Transactional(readOnly = true)
    public Money walletTotal() {
        return new Money(jdbc.sql("""
                SELECT NVL(SUM(balance), 0) FROM lg_accounts WHERE account_type = 'USER_WALLET'""")
                .query(BigDecimal.class).single());
    }

    @Override
    @Transactional(readOnly = true)
    public List<JournalView> journalsOf(String transactionReference) {
        record Row(String reference, String kind, Instant postedAt, EntryView entry) {
        }
        List<Row> rows = jdbc.sql("""
                SELECT j.reference, j.kind, j.posted_at, a.code, e.side, e.amount, e.balance_after
                FROM lg_journals j
                JOIN lg_entries e ON e.journal_id = j.id
                JOIN lg_accounts a ON a.id = e.account_id
                WHERE j.reference IN (:reference, :reference || '-DONE', :reference || '-RETURN')
                ORDER BY j.id, e.id""")
                .param("reference", transactionReference)
                .query((rs, row) -> new Row(rs.getString("reference"), rs.getString("kind"),
                        rs.getObject("posted_at", OffsetDateTime.class).toInstant(),
                        new EntryView(rs.getString("code"), rs.getString("side"), new Money(rs.getBigDecimal("amount")),
                                Optional.ofNullable(rs.getBigDecimal("balance_after")).map(Money::new).orElse(null))))
                .list();
        Map<String, List<Row>> byJournal = rows.stream()
                .collect(Collectors.groupingBy(Row::reference, LinkedHashMap::new, Collectors.toList()));
        return byJournal.values().stream()
                .map(journal -> new JournalView(journal.getFirst().reference(), journal.getFirst().kind(),
                        journal.getFirst().postedAt(), journal.stream().map(Row::entry).toList()))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Money systemBalance(SystemAccount account) {
        return new Money(balance(account, Optional.empty()));
    }

    @Override
    @Transactional
    public void closeDay(LocalDate date) {
        Instant endOfDay = VietnamTime.startOf(date.plusDays(1));
        for (SystemAccount account : SystemAccount.values()) {
            BigDecimal balance = balance(account, Optional.of(endOfDay));
            jdbc.sql("""
                    INSERT INTO lg_daily_balances (account_id, balance_date, balance)
                    SELECT a.id, :day, :balance FROM lg_accounts a
                    WHERE a.code = :code AND NOT EXISTS (
                      SELECT 1 FROM lg_daily_balances d WHERE d.account_id = a.id AND d.balance_date = :day)""")
                    .param("day", Date.valueOf(date), Types.DATE)
                    .param("balance", balance)
                    .param("code", account.code())
                    .update();
        }
    }

    private BigDecimal balance(SystemAccount account, Optional<Instant> until) {
        Instant end = until.orElse(Instant.parse("9999-01-01T00:00:00Z"));
        Snapshot snapshot = jdbc.sql("""
                SELECT d.balance_date, d.balance FROM lg_daily_balances d JOIN lg_accounts a ON a.id = d.account_id
                WHERE a.code = :code AND d.balance_date < :before
                ORDER BY d.balance_date DESC FETCH FIRST 1 ROWS ONLY""")
                .param("code", account.code())
                .param("before", Date.valueOf(until.map(time -> LocalDate.ofInstant(time, VietnamTime.ZONE).minusDays(1))
                        .orElse(LocalDate.of(9999, 1, 1))), Types.DATE)
                .query(Snapshot.class)
                .optional()
                .orElse(new Snapshot(LocalDate.of(1999, 12, 31), BigDecimal.ZERO));
        BigDecimal later = jdbc.sql("""
                SELECT NVL(SUM(CASE WHEN e.side = a.normal_side THEN e.amount ELSE -e.amount END), 0)
                FROM lg_journals j
                JOIN lg_entries e ON e.journal_id = j.id
                JOIN lg_accounts a ON a.id = e.account_id
                WHERE a.code = :code AND j.posted_at >= :from AND j.posted_at < :to""")
                .param("code", account.code())
                .param("from", VietnamTime.startOf(snapshot.balanceDate().plusDays(1)).atOffset(ZoneOffset.UTC),
                        Types.TIMESTAMP_WITH_TIMEZONE)
                .param("to", end.atOffset(ZoneOffset.UTC), Types.TIMESTAMP_WITH_TIMEZONE)
                .query(BigDecimal.class)
                .single();
        return snapshot.balance().add(later);
    }
}
