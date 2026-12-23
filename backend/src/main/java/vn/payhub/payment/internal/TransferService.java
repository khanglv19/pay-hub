package vn.payhub.payment.internal;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;
import java.util.List;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import vn.payhub.identity.PinVerifier;
import vn.payhub.identity.UserDirectory;
import vn.payhub.identity.UserInfo;
import vn.payhub.ledger.AccountRef;
import vn.payhub.ledger.JournalRequest;
import vn.payhub.ledger.Ledger;
import vn.payhub.shared.ApiException;
import vn.payhub.shared.Money;
import vn.payhub.shared.PayHubProperties;
import vn.payhub.shared.PhoneNumber;

@Service
class TransferService {

    record Command(long senderId, String receiverPhone, Money amount, String note, String pin, String idempotencyKey) {
    }

    private static final DateTimeFormatter REFERENCE_DATE =
            DateTimeFormatter.ofPattern("yyMMdd").withZone(ZoneId.of("Asia/Ho_Chi_Minh"));
    private static final String REFERENCE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    private final PinVerifier pins;
    private final UserDirectory users;
    private final Ledger ledger;
    private final TransactionRepository transactions;
    private final IdempotencyKeys idempotencyKeys;
    private final MonthlyLimit monthlyLimit;
    private final ApplicationEventPublisher events;
    private final TransactionTemplate transaction;
    private final PayHubProperties properties;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    TransferService(PinVerifier pins, UserDirectory users, Ledger ledger, TransactionRepository transactions,
            IdempotencyKeys idempotencyKeys, MonthlyLimit monthlyLimit, ApplicationEventPublisher events,
            TransactionTemplate transaction, PayHubProperties properties, Clock clock) {
        this.pins = pins;
        this.users = users;
        this.ledger = ledger;
        this.transactions = transactions;
        this.idempotencyKeys = idempotencyKeys;
        this.monthlyLimit = monthlyLimit;
        this.events = events;
        this.transaction = transaction;
        this.properties = properties;
        this.clock = clock;
    }

    /** Gửi lại cùng Idempotency-Key và cùng nội dung thì nhận lại giao dịch cũ, tiền chỉ trừ một lần. */
    TransactionView transfer(Command command) {
        pins.verify(command.senderId(), command.pin());

        String receiverPhone = PhoneNumber.normalize(command.receiverPhone());
        String note = command.note() == null || command.note().isBlank() ? null : command.note().strip();
        String requestHash = sha256(receiverPhone + "|" + command.amount() + "|" + (note == null ? "" : note));
        try {
            return transaction.execute(status -> execute(command, receiverPhone, note, requestHash));
        } catch (DuplicateKeyException e) {
            return previousResult(command, requestHash, e);
        }
    }

    private TransactionView execute(Command command, String receiverPhone, String note, String requestHash) {
        Instant now = clock.instant();
        String reference = newReference(now);
        idempotencyKeys.claim(command.senderId(), command.idempotencyKey(), requestHash, reference);

        Money minAmount = Money.of(properties.transfer().minAmount());
        if (command.amount().compareTo(minAmount) < 0) {
            throw ApiException.unprocessable("AMOUNT_TOO_SMALL", "Số tiền chuyển tối thiểu là " + minAmount + "đ.");
        }
        UserInfo sender = users.get(command.senderId());
        if (!sender.active()) {
            throw ApiException.forbidden("ACCOUNT_NOT_ACTIVE", "Tài khoản của bạn chưa thể giao dịch.");
        }
        UserInfo receiver = users.findActiveByPhone(receiverPhone).orElseThrow(TransferService::receiverNotFound);
        if (receiver.id() == sender.id()) {
            throw ApiException.unprocessable("SELF_TRANSFER", "Bạn không thể chuyển tiền cho chính mình.");
        }

        ledger.lockWallets(List.of(sender.id(), receiver.id()));
        monthlyLimit.consume(sender.id(), command.amount());

        Transaction saved = transactions.save(Transaction.transfer(reference, sender, receiver, command.amount(),
                Money.ZERO, note, now));
        ledger.post(JournalRequest.of(reference, "TRANSFER")
                .debit(AccountRef.wallet(sender.id()), command.amount())
                .credit(AccountRef.wallet(receiver.id()), command.amount())
                .build());
        events.publishEvent(saved.toEvent());
        return saved.viewedBy(sender.id());
    }

    private TransactionView previousResult(Command command, String requestHash, DuplicateKeyException cause) {
        IdempotencyKeys.Stored stored = idempotencyKeys.find(command.senderId(), command.idempotencyKey())
                .orElseThrow(() -> cause);
        if (!stored.requestHash().equals(requestHash)) {
            throw ApiException.unprocessable("IDEMPOTENCY_KEY_REUSED",
                    "Yêu cầu này đã được dùng cho một giao dịch khác. Vui lòng tạo giao dịch mới.");
        }
        return transactions.findOwn(command.senderId(), stored.transactionRef()).orElseThrow(() -> cause)
                .viewedBy(command.senderId());
    }

    static ApiException receiverNotFound() {
        return ApiException.notFound("RECIPIENT_NOT_FOUND", "Số điện thoại này chưa có ví PayHub.");
    }

    private String newReference(Instant now) {
        StringBuilder reference = new StringBuilder("PH").append(REFERENCE_DATE.format(now));
        for (int i = 0; i < 10; i++) {
            reference.append(REFERENCE_ALPHABET.charAt(random.nextInt(REFERENCE_ALPHABET.length())));
        }
        return reference.toString();
    }

    private static String sha256(String value) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
