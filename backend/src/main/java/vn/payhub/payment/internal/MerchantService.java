package vn.payhub.payment.internal;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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
import vn.payhub.shared.VietnamTime;

/** Cửa hàng, mã QR, thanh toán và hoàn tiền. Cửa hàng dùng chung ví với chủ của nó. */
@Service
class MerchantService {

    record Shop(String shopName, String staticCode, int todayCount, Money todayNet) {
    }

    enum QrStatus {
        ACTIVE, PAID, EXPIRED
    }

    /** @param amount null với mã tĩnh, người trả tự nhập */
    record QrCode(String code, long merchantId, String shopName, Money amount, String description, QrStatus status,
            Instant expiresAt, String paidRef) {
    }

    record PayCommand(long payerId, String code, Money amount, String pin, String idempotencyKey, Proof proof) {
    }

    record RefundCommand(long merchantId, String reference, String pin, String idempotencyKey) {
    }

    private static final Duration DYNAMIC_TTL = Duration.ofMinutes(15);
    private static final String SELECT_QR = """
            SELECT q.code, q.merchant_id, m.shop_name, q.amount, q.description, q.expires_at, q.paid_ref
            FROM pm_qr_codes q JOIN pm_merchants m ON m.user_id = q.merchant_id\s""";

    private final JdbcClient jdbc;
    private final PinVerifier pins;
    private final UserDirectory users;
    private final Ledger ledger;
    private final TransactionRepository transactions;
    private final OnceOnly onceOnly;
    private final References references;
    private final MonthlyLimit monthlyLimit;
    private final FeeRules fees;
    private final StepUpPolicy stepUp;
    private final ApplicationEventPublisher events;
    private final PayHubProperties properties;
    private final Clock clock;

    MerchantService(JdbcClient jdbc, PinVerifier pins, UserDirectory users, Ledger ledger,
            TransactionRepository transactions, OnceOnly onceOnly, References references, MonthlyLimit monthlyLimit,
            FeeRules fees, StepUpPolicy stepUp, ApplicationEventPublisher events, PayHubProperties properties,
            Clock clock) {
        this.jdbc = jdbc;
        this.pins = pins;
        this.users = users;
        this.ledger = ledger;
        this.transactions = transactions;
        this.onceOnly = onceOnly;
        this.references = references;
        this.monthlyLimit = monthlyLimit;
        this.fees = fees;
        this.stepUp = stepUp;
        this.events = events;
        this.properties = properties;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Optional<Shop> shop(long userId) {
        return jdbc.sql("""
                SELECT m.shop_name, q.code,
                  (SELECT COUNT(*) FROM pm_transactions t WHERE t.receiver_id = m.user_id AND t.type = 'QR_PAYMENT'
                    AND t.status = 'SUCCEEDED' AND t.refunded_ref IS NULL AND t.created_at >= :today) AS today_count,
                  (SELECT NVL(SUM(t.amount - t.fee), 0) FROM pm_transactions t WHERE t.receiver_id = m.user_id
                    AND t.type = 'QR_PAYMENT' AND t.status = 'SUCCEEDED' AND t.refunded_ref IS NULL
                    AND t.created_at >= :today) AS today_net
                FROM pm_merchants m JOIN pm_qr_codes q ON q.merchant_id = m.user_id AND q.amount IS NULL
                WHERE m.user_id = :userId""")
                .param("today", VietnamTime.startOf(VietnamTime.today(clock)).atOffset(ZoneOffset.UTC),
                        Types.TIMESTAMP_WITH_TIMEZONE)
                .param("userId", userId)
                .query((rs, row) -> new Shop(rs.getString("shop_name"), rs.getString("code"), rs.getInt("today_count"),
                        new Money(rs.getBigDecimal("today_net"))))
                .optional();
    }

    @Transactional
    public Shop open(long userId, String shopName) {
        if (!users.get(userId).active()) {
            throw TransferService.notActive();
        }
        if (shop(userId).isPresent()) {
            throw ApiException.conflict("SHOP_EXISTS", "Bạn đã mở cửa hàng rồi.");
        }
        jdbc.sql("INSERT INTO pm_merchants (user_id, shop_name, created_at) VALUES (:userId, :shopName, :now)")
                .param("userId", userId)
                .param("shopName", shopName.strip())
                .param("now", now(), Types.TIMESTAMP_WITH_TIMEZONE)
                .update();
        insertCode(userId, null, null, null);
        return shop(userId).orElseThrow();
    }

    @Transactional
    public QrCode createCode(long userId, Money amount, String description) {
        if (shop(userId).isEmpty()) {
            throw ApiException.conflict("NO_SHOP", "Bạn chưa mở cửa hàng.");
        }
        requireMinimum(amount);
        String code = insertCode(userId, amount, description == null || description.isBlank() ? null : description.strip(),
                now().plus(DYNAMIC_TTL));
        return code(code);
    }

    @Transactional(readOnly = true)
    public QrCode code(String code) {
        return jdbc.sql(SELECT_QR + "WHERE q.code = :code").param("code", code).query(this::toQrCode).optional()
                .orElseThrow(MerchantService::codeNotFound);
    }

    TransactionView pay(PayCommand command) {
        pins.verify(command.payerId(), command.pin());
        return onceOnly.run(command.payerId(), command.idempotencyKey(),
                "QR|" + command.code() + "|" + command.amount(), reference -> executePayment(command, reference));
    }

    private Transaction executePayment(PayCommand command, String reference) {
        // Khóa mã trước rồi mới khóa ví: hai người cùng quét một mã động thì chỉ một người trả được.
        QrCode qr = jdbc.sql(SELECT_QR + "WHERE q.code = :code FOR UPDATE OF q.paid_ref")
                .param("code", command.code()).query(this::toQrCode).optional()
                .orElseThrow(MerchantService::codeNotFound);
        if (qr.status() != QrStatus.ACTIVE) {
            throw ApiException.unprocessable("QR_" + qr.status(),
                    qr.status() == QrStatus.PAID ? "Mã QR này đã được thanh toán." : "Mã QR đã hết hạn.");
        }
        if (qr.amount() != null && !qr.amount().equals(command.amount())) {
            throw ApiException.unprocessable("AMOUNT_MISMATCH", "Số tiền không khớp với mã QR.");
        }
        requireMinimum(command.amount());
        UserInfo payer = users.get(command.payerId());
        UserInfo merchant = users.get(qr.merchantId());
        if (!payer.active()) {
            throw TransferService.notActive();
        }
        if (payer.id() == merchant.id()) {
            throw ApiException.unprocessable("SELF_TRANSFER", "Bạn không thể trả tiền cho cửa hàng của chính mình.");
        }

        ledger.lockWallets(List.of(payer.id(), merchant.id()));
        monthlyLimit.consume(payer.id(), command.amount());
        Transaction transaction = Transaction.qrPayment(reference, payer, merchant, qr.shopName(), command.amount(),
                fees.feeFor(TransactionType.QR_PAYMENT, command.amount()), qr.description(), clock.instant());
        ledger.post(JournalRequest.of(reference, "QR_PAYMENT")
                .debit(AccountRef.wallet(payer.id()), transaction.debited())
                .credit(AccountRef.wallet(merchant.id()), transaction.credited())
                .creditIfPositive(SystemAccount.FEE_REVENUE, transaction.fee())
                .build());
        transaction.strongAuth(stepUp.check(payer.id(), TransactionType.QR_PAYMENT, qr.code(), command.amount(),
                command.proof()));
        if (qr.amount() != null) {
            jdbc.sql("UPDATE pm_qr_codes SET paid_ref = :reference WHERE code = :code")
                    .param("reference", reference).param("code", qr.code()).update();
        }
        Transaction saved = transactions.save(transaction);
        events.publishEvent(saved.toEvent());
        return saved;
    }

    /** Hoàn toàn bộ bằng một giao dịch mới ngược chiều, giao dịch cũ không đổi số tiền. */
    TransactionView refund(RefundCommand command) {
        pins.verify(command.merchantId(), command.pin());
        return onceOnly.run(command.merchantId(), command.idempotencyKey(), "REFUND|" + command.reference(),
                reference -> executeRefund(command, reference));
    }

    private Transaction executeRefund(RefundCommand command, String reference) {
        Transaction payment = transactions.lockByReference(command.reference())
                .filter(candidate -> candidate.receiverId() != null && candidate.receiverId() == command.merchantId())
                .orElseThrow(() -> ApiException.notFound("TRANSACTION_NOT_FOUND", "Không tìm thấy giao dịch."));
        if (!payment.refundableBy(command.merchantId())) {
            throw ApiException.conflict("NOT_REFUNDABLE", "Giao dịch này không hoàn được hoặc đã hoàn rồi.");
        }
        ledger.lockWallets(List.of(payment.senderId(), command.merchantId()));
        Transaction refund = Transaction.refund(reference, payment, clock.instant());
        ledger.post(JournalRequest.of(reference, "REFUND")
                .debit(AccountRef.wallet(command.merchantId()), refund.debited())
                .debitIfPositive(SystemAccount.FEE_REVENUE, refund.fee())
                .credit(AccountRef.wallet(payment.senderId()), refund.credited())
                .build());
        monthlyLimit.giveBack(payment.senderId(), payment.amount(), payment.createdAt());
        Transaction saved = transactions.save(refund);
        events.publishEvent(saved.toEvent());
        return saved;
    }

    private void requireMinimum(Money amount) {
        Money min = Money.of(properties.transfer().minAmount());
        if (amount.compareTo(min) < 0) {
            throw ApiException.unprocessable("AMOUNT_TOO_SMALL", "Số tiền tối thiểu là " + min.display() + ".");
        }
    }

    private String insertCode(long merchantId, Money amount, String description, OffsetDateTime expiresAt) {
        String code = references.newQrCode();
        jdbc.sql("""
                INSERT INTO pm_qr_codes (code, merchant_id, amount, description, expires_at, created_at)
                VALUES (:code, :merchantId, :amount, :description, :expiresAt, :now)""")
                .param("code", code)
                .param("merchantId", merchantId)
                .param("amount", amount == null ? null : amount.value(), Types.NUMERIC)
                .param("description", description, Types.VARCHAR)
                .param("expiresAt", expiresAt, Types.TIMESTAMP_WITH_TIMEZONE)
                .param("now", now(), Types.TIMESTAMP_WITH_TIMEZONE)
                .update();
        return code;
    }

    private QrCode toQrCode(ResultSet rs, int row) throws SQLException {
        BigDecimal amount = rs.getBigDecimal("amount");
        OffsetDateTime expiresAt = rs.getObject("expires_at", OffsetDateTime.class);
        String paidRef = rs.getString("paid_ref");
        QrStatus status = paidRef != null ? QrStatus.PAID
                : expiresAt != null && expiresAt.toInstant().isBefore(clock.instant()) ? QrStatus.EXPIRED
                : QrStatus.ACTIVE;
        return new QrCode(rs.getString("code"), rs.getLong("merchant_id"), rs.getString("shop_name"),
                amount == null ? null : new Money(amount), rs.getString("description"), status,
                expiresAt == null ? null : expiresAt.toInstant(), paidRef);
    }

    private OffsetDateTime now() {
        return clock.instant().atOffset(ZoneOffset.UTC);
    }

    private static ApiException codeNotFound() {
        return ApiException.notFound("QR_NOT_FOUND", "Không tìm thấy mã QR này.");
    }
}
