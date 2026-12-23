package vn.payhub.payment.internal;

import java.time.Clock;
import java.util.List;

import org.springframework.stereotype.Service;

import vn.payhub.bankgateway.BankGateway;
import vn.payhub.bankgateway.BankOrder;
import vn.payhub.bankgateway.LinkedAccount;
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

/** Nạp và rút. Ở đây chỉ ghi nhận yêu cầu; {@link BankOrderSettlement} chốt khi ngân hàng có kết quả. */
@Service
class BankTransferService {

    record Command(long userId, Money amount, String pin, String idempotencyKey, Proof proof) {
    }

    private final PinVerifier pins;
    private final UserDirectory users;
    private final Ledger ledger;
    private final BankGateway bank;
    private final TransactionRepository transactions;
    private final OnceOnly onceOnly;
    private final FeeRules fees;
    private final StepUpPolicy stepUp;
    private final PayHubProperties properties;
    private final Clock clock;

    BankTransferService(PinVerifier pins, UserDirectory users, Ledger ledger, BankGateway bank,
            TransactionRepository transactions, OnceOnly onceOnly, FeeRules fees, StepUpPolicy stepUp, PayHubProperties properties,
            Clock clock) {
        this.pins = pins;
        this.users = users;
        this.ledger = ledger;
        this.bank = bank;
        this.transactions = transactions;
        this.onceOnly = onceOnly;
        this.fees = fees;
        this.stepUp = stepUp;
        this.properties = properties;
        this.clock = clock;
    }

    /** Ví chỉ được cộng tiền sau khi ngân hàng báo đã trừ tài khoản của khách. */
    TransactionView topUp(Command command) {
        pins.verify(command.userId(), command.pin());
        return onceOnly.run(command.userId(), command.idempotencyKey(), "TOP_UP|" + command.amount(), reference -> {
            UserInfo user = checkedUser(command);
            LinkedAccount account = linkedAccount(user);
            ledger.lockWallets(List.of(user.id()));
            Transaction saved = transactions.save(Transaction.topUp(reference, user, account, command.amount(),
                    Money.ZERO, clock.instant()));
            bank.submit(new BankOrder(reference, BankOrder.Kind.TOP_UP, user.id(), command.amount()));
            return saved;
        });
    }

    /** Tiền và phí rời ví ngay vào tài khoản chờ, để khách không tiêu được khoản đang rút. */
    TransactionView withdraw(Command command) {
        pins.verify(command.userId(), command.pin());
        return onceOnly.run(command.userId(), command.idempotencyKey(), "WITHDRAWAL|" + command.amount(), reference -> {
            UserInfo user = checkedUser(command);
            LinkedAccount account = linkedAccount(user);
            Transaction transaction = Transaction.withdrawal(reference, user, account, command.amount(),
                    fees.feeFor(TransactionType.WITHDRAWAL, command.amount()), clock.instant());
            ledger.lockWallets(List.of(user.id()));
            ledger.post(JournalRequest.of(reference, "WITHDRAWAL_HOLD")
                    .debit(AccountRef.wallet(user.id()), transaction.debited())
                    .credit(SystemAccount.PAYOUT_CLEARING, transaction.debited())
                    .build());
            transaction.strongAuth(stepUp.check(user.id(), TransactionType.WITHDRAWAL, "", command.amount(),
                    command.proof()));
            Transaction saved = transactions.save(transaction);
            bank.submit(new BankOrder(reference, BankOrder.Kind.WITHDRAWAL, user.id(), command.amount()));
            return saved;
        });
    }

    private UserInfo checkedUser(Command command) {
        Money min = Money.of(properties.bankTransfer().minAmount());
        Money max = Money.of(properties.bankTransfer().maxAmount());
        if (command.amount().compareTo(min) < 0 || command.amount().compareTo(max) > 0) {
            throw ApiException.unprocessable("AMOUNT_OUT_OF_RANGE",
                    "Mỗi lần nạp hoặc rút từ " + min.display() + " đến " + max.display() + ".");
        }
        UserInfo user = users.get(command.userId());
        if (!user.active()) {
            throw TransferService.notActive();
        }
        return user;
    }

    private LinkedAccount linkedAccount(UserInfo user) {
        return bank.linkedAccount(user.id())
                .orElseThrow(() -> ApiException.conflict("BANK_NOT_LINKED", "Bạn chưa liên kết ngân hàng."));
    }
}
