package vn.payhub.payment.internal;

import java.sql.Types;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Limit;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import vn.payhub.identity.UserDirectory;
import vn.payhub.ledger.AccountRef;
import vn.payhub.ledger.AccountRef.SystemAccount;
import vn.payhub.ledger.JournalRequest;
import vn.payhub.ledger.Ledger;
import vn.payhub.payment.PaymentOperations;
import vn.payhub.shared.Money;
import vn.payhub.shared.VietnamTime;

@Service
class PaymentOperationsService implements PaymentOperations {

    private final TransactionRepository transactions;
    private final FeeRules fees;
    private final References references;
    private final UserDirectory users;
    private final Ledger ledger;
    private final ApplicationEventPublisher events;
    private final JdbcClient jdbc;
    private final Clock clock;

    PaymentOperationsService(TransactionRepository transactions, FeeRules fees, References references,
            UserDirectory users, Ledger ledger, ApplicationEventPublisher events, JdbcClient jdbc, Clock clock) {
        this.transactions = transactions;
        this.fees = fees;
        this.references = references;
        this.users = users;
        this.ledger = ledger;
        this.events = events;
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public List<TransactionRecord> search(Filter filter) {
        String text = filter.text() == null || filter.text().isBlank() ? null : filter.text().strip().toUpperCase();
        return transactions.search(text, filter.type(),
                filter.status() == null ? null : Transaction.Status.valueOf(filter.status()), filter.userId(),
                filter.before() == null ? Long.MAX_VALUE : filter.before(), Limit.of(filter.limit()))
                .stream().map(Transaction::toRecord).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<TransactionRecord> find(String reference) {
        return transactions.findByReference(reference).map(Transaction::toRecord);
    }

    @Override
    @Transactional(readOnly = true)
    public List<DayTotal> dailyTotals(int days) {
        LocalDate first = VietnamTime.today(clock).minusDays(days - 1);
        Map<LocalDate, DayTotal> found = jdbc.sql("""
                SELECT TRUNC(CAST(created_at AT TIME ZONE 'Asia/Ho_Chi_Minh' AS DATE)) AS day, COUNT(*) AS total_count,
                  SUM(amount) AS total_amount
                FROM pm_transactions
                WHERE status = 'SUCCEEDED' AND created_at >= :from
                GROUP BY TRUNC(CAST(created_at AT TIME ZONE 'Asia/Ho_Chi_Minh' AS DATE))""")
                .param("from", VietnamTime.startOf(first).atOffset(ZoneOffset.UTC), Types.TIMESTAMP_WITH_TIMEZONE)
                .query((rs, row) -> new DayTotal(rs.getDate("day").toLocalDate(), rs.getInt("total_count"),
                        new Money(rs.getBigDecimal("total_amount"))))
                .list().stream().collect(Collectors.toMap(DayTotal::day, Function.identity()));
        return first.datesUntil(first.plusDays(days))
                .map(day -> found.getOrDefault(day, new DayTotal(day, 0, Money.ZERO)))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public int countByStatus(String status) {
        return transactions.countByStatus(Transaction.Status.valueOf(status));
    }

    @Override
    @Transactional(readOnly = true)
    public List<FeeRule> feeRules() {
        return fees.all();
    }

    @Override
    @Transactional
    public void changeFee(FeeRule rule) {
        fees.change(rule);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public String adjust(long userId, boolean credit, Money amount, SystemAccount counterpart, String reason) {
        String reference = references.newTransaction();
        AccountRef wallet = AccountRef.wallet(userId);
        ledger.post(JournalRequest.of(reference, "ADJUSTMENT")
                .debit(credit ? counterpart : wallet, amount)
                .credit(credit ? wallet : counterpart, amount)
                .build());
        Transaction saved = transactions.save(
                Transaction.adjustment(reference, users.get(userId), credit, amount, reason, clock.instant()));
        events.publishEvent(saved.toEvent());
        return reference;
    }
}
