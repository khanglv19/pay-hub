package vn.payhub.payment.internal;

import java.time.Clock;
import java.util.List;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import vn.payhub.identity.PinVerifier;
import vn.payhub.identity.UserDirectory;
import vn.payhub.identity.UserInfo;
import vn.payhub.ledger.AccountRef;
import vn.payhub.ledger.AccountRef.SystemAccount;
import vn.payhub.ledger.JournalRequest;
import vn.payhub.ledger.Ledger;
import vn.payhub.payment.TransactionType;
import vn.payhub.shared.ApiException;
import vn.payhub.shared.Money;
import vn.payhub.shared.PayHubProperties;
import vn.payhub.shared.PhoneNumber;

@Service
class TransferService {

    record Command(long senderId, String receiverPhone, Money amount, String note, String pin, String idempotencyKey,
            Proof proof) {
    }

    private final PinVerifier pins;
    private final UserDirectory users;
    private final Ledger ledger;
    private final TransactionRepository transactions;
    private final OnceOnly onceOnly;
    private final MonthlyLimit monthlyLimit;
    private final FeeRules fees;
    private final StepUpPolicy stepUp;
    private final ApplicationEventPublisher events;
    private final PayHubProperties properties;
    private final Clock clock;

    TransferService(PinVerifier pins, UserDirectory users, Ledger ledger, TransactionRepository transactions,
            OnceOnly onceOnly, MonthlyLimit monthlyLimit, FeeRules fees, StepUpPolicy stepUp, ApplicationEventPublisher events,
            PayHubProperties properties, Clock clock) {
        this.pins = pins;
        this.users = users;
        this.ledger = ledger;
        this.transactions = transactions;
        this.onceOnly = onceOnly;
        this.monthlyLimit = monthlyLimit;
        this.fees = fees;
        this.stepUp = stepUp;
        this.events = events;
        this.properties = properties;
        this.clock = clock;
    }

    TransactionView transfer(Command command) {
        pins.verify(command.senderId(), command.pin());

        String receiverPhone = PhoneNumber.normalize(command.receiverPhone());
        String note = command.note() == null || command.note().isBlank() ? null : command.note().strip();
        return onceOnly.run(command.senderId(), command.idempotencyKey(),
                receiverPhone + "|" + command.amount() + "|" + (note == null ? "" : note),
                reference -> execute(command, receiverPhone, note, reference));
    }

    private Transaction execute(Command command, String receiverPhone, String note, String reference) {
        Money minAmount = Money.of(properties.transfer().minAmount());
        if (command.amount().compareTo(minAmount) < 0) {
            throw ApiException.unprocessable("AMOUNT_TOO_SMALL", "Số tiền chuyển tối thiểu là " + minAmount.display() + ".");
        }
        UserInfo sender = users.get(command.senderId());
        if (!sender.active()) {
            throw notActive();
        }
        UserInfo receiver = users.findActiveByPhone(receiverPhone).orElseThrow(TransferService::receiverNotFound);
        if (receiver.id() == sender.id()) {
            throw ApiException.unprocessable("SELF_TRANSFER", "Bạn không thể chuyển tiền cho chính mình.");
        }

        ledger.lockWallets(List.of(sender.id(), receiver.id()));
        monthlyLimit.consume(sender.id(), command.amount());

        Transaction transaction = Transaction.transfer(reference, sender, receiver, command.amount(),
                fees.feeFor(TransactionType.TRANSFER, command.amount()), note, clock.instant());
        ledger.post(JournalRequest.of(reference, "TRANSFER")
                .debit(AccountRef.wallet(sender.id()), transaction.debited())
                .credit(AccountRef.wallet(receiver.id()), transaction.credited())
                .creditIfPositive(SystemAccount.FEE_REVENUE, transaction.fee())
                .build());
        transaction.strongAuth(stepUp.check(sender.id(), TransactionType.TRANSFER, receiverPhone, command.amount(),
                command.proof()));
        Transaction saved = transactions.save(transaction);
        events.publishEvent(saved.toEvent());
        return saved;
    }

    static ApiException notActive() {
        return ApiException.forbidden("ACCOUNT_NOT_ACTIVE", "Tài khoản của bạn chưa thể giao dịch.");
    }

    static ApiException receiverNotFound() {
        return ApiException.notFound("RECIPIENT_NOT_FOUND", "Số điện thoại này chưa có ví PayHub.");
    }
}
