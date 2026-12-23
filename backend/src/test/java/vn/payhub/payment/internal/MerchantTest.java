package vn.payhub.payment.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import vn.payhub.identity.UserInfo;
import vn.payhub.ledger.AccountRef.SystemAccount;
import vn.payhub.ledger.Ledger;
import vn.payhub.ledger.LedgerAudit;
import vn.payhub.payment.internal.MerchantService.PayCommand;
import vn.payhub.payment.internal.MerchantService.QrStatus;
import vn.payhub.payment.internal.MerchantService.RefundCommand;
import vn.payhub.shared.ApiException;
import vn.payhub.shared.Money;
import vn.payhub.support.IntegrationTest;
import vn.payhub.support.TestClock;
import vn.payhub.support.Wallets;

/** QR, phí người bán, hoàn tiền và các ngưỡng xác thực tăng cường. */
@IntegrationTest
class MerchantTest {

    @Autowired
    MerchantService merchants;
    @Autowired
    TransferService transfers;
    @Autowired
    PaymentQueries queries;
    @Autowired
    Ledger ledger;
    @Autowired
    LedgerAudit audit;
    @Autowired
    Wallets wallets;
    @Autowired
    TestClock clock;

    @Test
    void paymentTakesTheFeeFromTheShopAndRefundUndoesAllOfIt() {
        UserInfo payer = wallets.create(500_000);
        UserInfo merchant = wallets.create(0);
        String code = merchants.open(merchant.id(), "Cà phê Góc Phố").staticCode();
        Money feesBefore = audit.systemBalance(SystemAccount.FEE_REVENUE);

        String payment = merchants.pay(pay(payer, code, 150_050)).reference();
        assertThat(balance(payer)).isEqualTo(Money.of(349_950));
        assertThat(balance(merchant)).isEqualTo(Money.of(148_550)); // phí 1% là 1.500,5đ, làm tròn xuống
        TransactionView seenByPayer = queries.transaction(payer.id(), payment);
        assertThat(seenByPayer.fee()).isEqualTo(Money.ZERO);
        assertThat(seenByPayer.counterpartyName()).isEqualTo("Cà phê Góc Phố");
        assertThat(seenByPayer.refundable()).isFalse();
        assertThat(queries.transaction(merchant.id(), payment).refundable()).isTrue();
        assertThat(queries.wallet(payer.id()).monthlyUsed()).isEqualTo(Money.of(150_050));

        assertThat(outcome(() -> merchants.refund(refund(payer, payment)))).isEqualTo("TRANSACTION_NOT_FOUND");
        String refund = merchants.refund(refund(merchant, payment)).reference();
        assertThat(balance(payer)).isEqualTo(Money.of(500_000));
        assertThat(balance(merchant)).isEqualTo(Money.ZERO);
        assertThat(audit.systemBalance(SystemAccount.FEE_REVENUE)).isEqualTo(feesBefore);
        assertThat(queries.wallet(payer.id()).monthlyUsed()).isEqualTo(Money.ZERO);
        assertThat(queries.transaction(payer.id(), payment).refundedRef()).isEqualTo(refund);
        assertThat(outcome(() -> merchants.refund(refund(merchant, payment)))).isEqualTo("NOT_REFUNDABLE");
        assertThat(audit.check().driftedWallets()).isZero();
    }

    @Test
    void dynamicCodeIsPaidOnceEvenWhenManyScanIt() throws Exception {
        UserInfo merchant = wallets.create(0);
        merchants.open(merchant.id(), "Tạp hóa Mai");
        String code = merchants.createCode(merchant.id(), Money.of(100_000), "2 ly trà").code();
        List<Future<String>> results = new ArrayList<>();
        try (var executor = Executors.newFixedThreadPool(8)) {
            for (int i = 0; i < 8; i++) {
                UserInfo payer = wallets.create(100_000);
                results.add(executor.submit(() -> outcome(() -> merchants.pay(pay(payer, code, 100_000)))));
            }
        }
        List<String> outcomes = new ArrayList<>();
        for (Future<String> result : results) {
            outcomes.add(result.get());
        }
        assertThat(outcomes).filteredOn("OK"::equals).hasSize(1);
        assertThat(outcomes).filteredOn("QR_PAID"::equals).hasSize(7);
        assertThat(merchants.code(code).status()).isEqualTo(QrStatus.PAID);
        assertThat(balance(merchant)).isEqualTo(Money.of(99_000));
        assertThat(merchants.shop(merchant.id()).orElseThrow().todayNet()).isEqualTo(Money.of(99_000));
    }

    @Test
    void codesCanExpireAndCannotBeRepriced() {
        UserInfo merchant = wallets.create(100_000);
        UserInfo payer = wallets.create(100_000);
        assertThat(outcome(() -> merchants.createCode(payer.id(), Money.of(10_000), null))).isEqualTo("NO_SHOP");
        merchants.open(merchant.id(), "Tiệm sách");
        String code = merchants.createCode(merchant.id(), Money.of(50_000), null).code();

        assertThat(outcome(() -> merchants.pay(pay(payer, code, 1_000)))).isEqualTo("AMOUNT_MISMATCH");
        assertThat(outcome(() -> merchants.pay(pay(merchant, code, 50_000)))).isEqualTo("SELF_TRANSFER");
        assertThat(outcome(() -> merchants.pay(pay(payer, "QRKHONGCO", 50_000)))).isEqualTo("QR_NOT_FOUND");
        clock.advance(Duration.ofMinutes(16));
        assertThat(outcome(() -> merchants.pay(pay(payer, code, 50_000)))).isEqualTo("QR_EXPIRED");
    }

    @Test
    void largeOrManyTransfersNeedStrongAuthentication() {
        clock.advance(Duration.ofDays(1));
        UserInfo sender = wallets.create(90_000_000);
        UserInfo receiver = wallets.create(0);
        String to = receiver.phone();
        // Thiết bị lạ: từ 2 triệu phải xác thực.
        assertThat(transfer(sender, to, 1_999_999, null)).isEqualTo("OK");
        assertThat(transfer(sender, to, 2_000_000, null)).isEqualTo("STEP_UP_REQUIRED");

        // Xác thực chỉ dùng cho đúng số tiền, đúng người nhận, đúng chủ và một lần.
        String stepUp = wallets.stepUp(sender, "TRANSFER", to, 10_000_001);
        assertThat(transfer(sender, to, 10_000_002, stepUp)).isEqualTo("STEP_UP_REQUIRED");
        assertThat(transfer(sender, to, 10_000_001, stepUp)).isEqualTo("OK");
        assertThat(transfer(sender, to, 10_000_001, stepUp)).isEqualTo("STEP_UP_REQUIRED");
        assertThat(transfer(receiver, sender.phone(), 2_000_000, wallets.stepUp(sender, "TRANSFER", sender.phone(),
                2_000_000))).isEqualTo("STEP_UP_REQUIRED");

        // Sau một lần xác thực, tổng trong ngày tính lại từ đầu: 11 lần 1,8 triệu là 19,8 triệu, lần thứ 12 thì vượt 20.
        for (int i = 0; i < 11; i++) {
            assertThat(transfer(sender, to, 1_800_000, null)).isEqualTo("OK");
        }
        assertThat(transfer(sender, to, 1_800_000, null)).isEqualTo("STEP_UP_REQUIRED");
        assertThat(queries.limits(sender.id()).movedToday()).isEqualTo(Money.of(19_800_000));
        clock.advance(Duration.ofDays(1));
        assertThat(transfer(sender, to, 1_800_000, null)).isEqualTo("OK");
    }

    /** Môi trường test đặt ngưỡng 60 lần trong 5 phút. */
    @Test
    void aBurstOfTransfersIsStoppedUntilThingsCalmDown() {
        UserInfo sender = wallets.create(100_000);
        UserInfo receiver = wallets.create(0);
        for (int i = 0; i < 60; i++) {
            assertThat(transfer(sender, receiver.phone(), 1_000, null)).isEqualTo("OK");
        }
        assertThat(transfer(sender, receiver.phone(), 1_000, null)).isEqualTo("STEP_UP_REQUIRED");
        clock.advance(Duration.ofMinutes(6));
        assertThat(transfer(sender, receiver.phone(), 1_000, null)).isEqualTo("OK");
    }

    @Test
    void lockedWalletCannotPayOrReceive() {
        UserInfo sender = wallets.create(100_000);
        UserInfo receiver = wallets.create(0);
        ledger.setWalletLocked(receiver.id(), true);
        assertThat(transfer(sender, receiver.phone(), 10_000, null)).isEqualTo("WALLET_LOCKED");
        ledger.setWalletLocked(receiver.id(), false);
        assertThat(transfer(sender, receiver.phone(), 10_000, null)).isEqualTo("OK");
    }

    private String transfer(UserInfo from, String toPhone, long amount, String stepUpId) {
        return outcome(() -> transfers.transfer(new TransferService.Command(from.id(), toPhone, Money.of(amount), null,
                Wallets.PIN, UUID.randomUUID().toString(), new Proof(stepUpId, null))));
    }

    private static PayCommand pay(UserInfo payer, String code, long amount) {
        return new PayCommand(payer.id(), code, Money.of(amount), Wallets.PIN, UUID.randomUUID().toString(),
                new Proof(null, null));
    }

    private static RefundCommand refund(UserInfo merchant, String reference) {
        return new RefundCommand(merchant.id(), reference, Wallets.PIN, UUID.randomUUID().toString());
    }

    private static String outcome(Supplier<?> action) {
        try {
            action.get();
            return "OK";
        } catch (ApiException e) {
            return e.code();
        }
    }

    private Money balance(UserInfo user) {
        return ledger.walletBalance(user.id());
    }
}
