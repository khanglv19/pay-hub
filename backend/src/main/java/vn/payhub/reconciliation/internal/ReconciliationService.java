package vn.payhub.reconciliation.internal;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import vn.payhub.bankgateway.BankRecords;
import vn.payhub.bankgateway.BankRecords.OrderRecord;
import vn.payhub.ledger.LedgerAudit;
import vn.payhub.reconciliation.Reconciliation;
import vn.payhub.shared.ApiException;
import vn.payhub.shared.Money;
import vn.payhub.shared.VietnamTime;

/** Mỗi dòng sao kê được xử lý trong một transaction ngắn, nên đối soát không chặn khách giao dịch. */
@Service
class ReconciliationService implements Reconciliation {

    private static final Logger log = LoggerFactory.getLogger(ReconciliationService.class);

    enum Outcome {
        MATCHED, AUTO_SETTLED, MISMATCH, UNREADABLE
    }

    private record Line(String reference, String kind, Money amount) {

        static Optional<Line> parse(String raw) {
            String[] fields = raw.split(",", -1);
            if (fields.length != 4) {
                return Optional.empty();
            }
            try {
                return Optional.of(new Line(fields[0], fields[1], new Money(new BigDecimal(fields[2]))));
            } catch (IllegalArgumentException e) {
                return Optional.empty();
            }
        }
    }

    private final BankRecords bank;
    private final LedgerAudit ledger;
    private final ReconciliationStore store;
    private final TransactionTemplate transaction;
    private final Clock clock;

    ReconciliationService(BankRecords bank, LedgerAudit ledger, ReconciliationStore store,
            TransactionTemplate transaction, Clock clock) {
        this.bank = bank;
        this.ledger = ledger;
        this.store = store;
        this.transaction = transaction;
        this.clock = clock;
    }

    @Scheduled(cron = "${payhub.reconciliation.cron}", zone = "Asia/Ho_Chi_Minh")
    void daily() {
        LocalDate yesterday = VietnamTime.today(clock).minusDays(1);
        if (store.isDone(yesterday)) {
            return;
        }
        ledger.closeDay(yesterday);
        try {
            reconcile(yesterday);
        } catch (ApiException e) {
            log.info("Bỏ qua đối soát ngày {}: {}", yesterday, e.getMessage());
        }
    }

    @Override
    public Run reconcile(LocalDate date) {
        if (!date.isBefore(VietnamTime.today(clock))) {
            throw ApiException.unprocessable("DAY_NOT_OVER", "Chỉ đối soát được ngày đã qua.");
        }
        long runId;
        try {
            runId = store.start(date);
        } catch (DuplicateKeyException e) {
            throw ApiException.conflict("ALREADY_RUNNING", "Ngày này đang được đối soát.");
        }
        try {
            process(runId, date);
        } catch (RuntimeException e) {
            log.error("Đối soát ngày {} lỗi", date, e);
            store.fail(runId);
        }
        Run run = store.run(runId);
        if (run.mismatchCount() != null && run.mismatchCount() > 0) {
            log.warn("Đối soát ngày {} có {} sai lệch mới", date, run.mismatchCount());
        }
        return run;
    }

    private void process(long runId, LocalDate date) {
        List<String> lines = bank.downloadStatement(date);
        Set<String> seen = new HashSet<>();
        int[] outcomes = new int[Outcome.values().length];
        for (int i = 0; i < lines.size(); i++) {
            int lineNo = i + 1;
            String raw = lines.get(i);
            Outcome outcome = transaction.execute(status -> {
                Outcome result = Line.parse(raw).map(line -> match(runId, line, seen)).orElse(Outcome.UNREADABLE);
                store.saveLine(runId, lineNo, raw, result);
                return result;
            });
            outcomes[outcome.ordinal()]++;
        }
        int payhubOnly = transaction.execute(status -> findMissing(runId, date));
        store.finish(runId, lines.size(), outcomes[Outcome.MATCHED.ordinal()], outcomes[Outcome.AUTO_SETTLED.ordinal()],
                outcomes[Outcome.MISMATCH.ordinal()] + outcomes[Outcome.UNREADABLE.ordinal()] + payhubOnly,
                ledger.check(), bank.escrowBalance());
    }

    private Outcome match(long runId, Line line, Set<String> seen) {
        Optional<OrderRecord> found = bank.find(line.reference());
        Money ours = found.map(OrderRecord::amount).orElse(null);
        if (!seen.add(line.reference())) {
            store.addMismatch(runId, line.reference(), Kind.DUPLICATE_LINE, Status.OPEN, line.amount(), ours);
            return Outcome.MISMATCH;
        }
        if (found.isEmpty() || found.get().status() == BankRecords.Status.FAILED) {
            store.addMismatch(runId, line.reference(), Kind.BANK_ONLY, Status.OPEN, line.amount(), ours);
            return Outcome.MISMATCH;
        }
        OrderRecord order = found.get();
        if (!order.amount().equals(line.amount()) || !order.kind().bankKind().equals(line.kind())) {
            store.addMismatch(runId, line.reference(), Kind.AMOUNT_DIFF, Status.OPEN, line.amount(), ours);
            return Outcome.MISMATCH;
        }
        store.foundOnStatement(line.reference());
        bank.markReconciled(line.reference());
        if (order.status() == BankRecords.Status.SUCCEEDED) {
            return Outcome.MATCHED;
        }
        bank.settleSucceeded(line.reference());
        return Outcome.AUTO_SETTLED;
    }

    /** @return số sai lệch mới */
    private int findMissing(long runId, LocalDate date) {
        int added = 0;
        for (OrderRecord order : bank.unreconciledBefore(VietnamTime.startOf(date.plusDays(1)))) {
            if (store.hasAmountDiff(order.reference())) {
                continue;
            }
            LocalDate completedOn = LocalDate.ofInstant(order.completedAt(), VietnamTime.ZONE);
            Status status = completedOn.isBefore(date) ? Status.OPEN : Status.WAITING;
            if (store.addMismatch(runId, order.reference(), Kind.PAYHUB_ONLY, status, null, order.amount())) {
                added++;
            }
        }
        return added;
    }

    @Override
    public List<Run> latestRuns(int limit) {
        return store.latestRuns(limit);
    }

    @Override
    public List<Mismatch> mismatches(int limit) {
        return store.mismatches(limit);
    }

    @Override
    public int openMismatches() {
        return store.openMismatches();
    }

    @Override
    public void resolve(long mismatchId, String resolution) {
        if (!store.resolve(mismatchId, resolution)) {
            throw ApiException.conflict("MISMATCH_CLOSED", "Sai lệch này đã được xử lý.");
        }
    }
}
