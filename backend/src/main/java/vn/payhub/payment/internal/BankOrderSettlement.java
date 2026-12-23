package vn.payhub.payment.internal;

import java.time.Clock;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import vn.payhub.bankgateway.BankOrderCompleted;
import vn.payhub.bankgateway.BankOrderStuck;
import vn.payhub.ledger.AccountRef;
import vn.payhub.ledger.AccountRef.SystemAccount;
import vn.payhub.ledger.JournalRequest;
import vn.payhub.ledger.Ledger;
import vn.payhub.payment.TransactionType;
import vn.payhub.shared.Money;

/** Chốt tiền theo kết quả của ngân hàng, trong cùng transaction với việc chốt lệnh. */
@Component
class BankOrderSettlement {

    private final TransactionRepository transactions;
    private final Ledger ledger;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    BankOrderSettlement(TransactionRepository transactions, Ledger ledger, ApplicationEventPublisher events,
            Clock clock) {
        this.transactions = transactions;
        this.ledger = ledger;
        this.events = events;
        this.clock = clock;
    }

    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void on(BankOrderCompleted event) {
        Transaction transaction = transactions.findByReference(event.reference()).orElseThrow();
        if (transaction.settled()) {
            return;
        }
        if (event.succeeded()) {
            transaction.succeed(clock.instant());
            ledger.post(transaction.type() == TransactionType.TOP_UP ? toppedUp(transaction) : paidOut(transaction));
            events.publishEvent(transaction.toEvent());
        } else {
            transaction.fail(describe(event.reason()), clock.instant());
            if (transaction.type() == TransactionType.WITHDRAWAL) {
                ledger.post(returned(transaction));
            }
            events.publishEvent(transaction.toFailedEvent());
        }
    }

    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void on(BankOrderStuck event) {
        transactions.findByReference(event.reference()).orElseThrow().needsReview();
    }

    private static JournalRequest toppedUp(Transaction transaction) {
        return JournalRequest.of(transaction.reference(), "TOP_UP")
                .debit(SystemAccount.BANK_ESCROW, transaction.amount())
                .credit(AccountRef.wallet(transaction.userId()), transaction.amount())
                .build();
    }

    private static JournalRequest paidOut(Transaction transaction) {
        JournalRequest.Builder journal = JournalRequest.of(transaction.reference() + "-DONE", "WITHDRAWAL")
                .debit(SystemAccount.PAYOUT_CLEARING, held(transaction))
                .credit(SystemAccount.BANK_ESCROW, transaction.amount());
        if (transaction.fee().isPositive()) {
            journal.credit(SystemAccount.FEE_REVENUE, transaction.fee());
        }
        return journal.build();
    }

    private static JournalRequest returned(Transaction transaction) {
        return JournalRequest.of(transaction.reference() + "-RETURN", "WITHDRAWAL_RETURN")
                .debit(SystemAccount.PAYOUT_CLEARING, held(transaction))
                .credit(AccountRef.wallet(transaction.userId()), held(transaction))
                .build();
    }

    private static Money held(Transaction transaction) {
        return transaction.amount().plus(transaction.fee());
    }

    private static String describe(String reason) {
        return switch (reason == null ? "" : reason) {
            case "INSUFFICIENT_FUNDS" -> "Tài khoản ngân hàng không đủ tiền.";
            case "LINK_NOT_FOUND" -> "Liên kết ngân hàng không còn hiệu lực, vui lòng liên kết lại.";
            default -> "Ngân hàng từ chối giao dịch.";
        };
    }
}
