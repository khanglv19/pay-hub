package vn.payhub.payment.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.Executors;

import org.awaitility.Awaitility;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import vn.payhub.identity.UserInfo;
import vn.payhub.ledger.AccountRef.SystemAccount;
import vn.payhub.ledger.Ledger;
import vn.payhub.ledger.LedgerAudit;
import vn.payhub.payment.internal.Transaction.Status;
import vn.payhub.reconciliation.Reconciliation;
import vn.payhub.reconciliation.Reconciliation.Mismatch;
import vn.payhub.shared.Money;
import vn.payhub.shared.VietnamTime;
import vn.payhub.support.FakeBank;
import vn.payhub.support.FakeBank.Script;
import vn.payhub.support.IntegrationTest;
import vn.payhub.support.RecordingMailSender;
import vn.payhub.support.TestClock;
import vn.payhub.support.Wallets;

/** Nạp, rút và đối soát với một ngân hàng có thể lỗi theo kịch bản. */
@IntegrationTest
class BankTransferTest {

    private static final long FEE = 3_000;

    @Autowired
    BankTransferService service;
    @Autowired
    PaymentQueries queries;
    @Autowired
    Reconciliation reconciliation;
    @Autowired
    Ledger ledger;
    @Autowired
    LedgerAudit audit;
    @Autowired
    Wallets wallets;
    @Autowired
    FakeBank bank;
    @Autowired
    MockMvcTester mvc;
    @Autowired
    TestClock clock;
    @Autowired
    RecordingMailSender mail;

    @Test
    void walletIsCreditedOnlyWhenTheBankConfirmsAndOnlyOnce() throws Exception {
        UserInfo user = wallets.create(0);
        String reference = topUp(user, 100_000);
        awaitSent(reference);
        assertThat(status(user, reference)).isEqualTo(Status.PROCESSING);
        assertThat(balance(user)).isEqualTo(Money.ZERO);

        String eventId = UUID.randomUUID().toString();
        FakeBank.Webhook webhook = webhook(eventId, reference, 100_000, "SUCCEEDED", null);
        try (var executor = Executors.newFixedThreadPool(8)) {
            for (int i = 0; i < 8; i++) {
                executor.submit(() -> assertThat(post(webhook)).isEqualTo(204));
            }
        }
        // Cùng kết quả nhưng khác mã sự kiện cũng không cộng thêm.
        assertThat(post(webhook(UUID.randomUUID().toString(), reference, 100_000, "SUCCEEDED", null))).isEqualTo(204);

        assertThat(status(user, reference)).isEqualTo(Status.SUCCEEDED);
        assertThat(balance(user)).isEqualTo(Money.of(100_000));
        assertHealthy();
    }

    @Test
    void withdrawalHoldsMoneyThenPaysTheBankAndTheFee() {
        UserInfo user = wallets.create(1_000_000);
        Money feesBefore = audit.systemBalance(SystemAccount.FEE_REVENUE);

        String reference = withdraw(user, 500_000);
        assertThat(balance(user)).isEqualTo(Money.of(500_000 - FEE));
        awaitSent(reference);
        post(webhook(UUID.randomUUID().toString(), reference, 500_000, "SUCCEEDED", null));

        TransactionView view = queries.transaction(user.id(), reference);
        assertThat(view.status()).isEqualTo(Status.SUCCEEDED);
        assertThat(view.fee()).isEqualTo(Money.of(FEE));
        assertThat(view.counterpartyName()).isEqualTo("Ngân hàng Sông Hồng");
        assertThat(balance(user)).isEqualTo(Money.of(500_000 - FEE));
        assertThat(audit.systemBalance(SystemAccount.FEE_REVENUE)).isEqualTo(feesBefore.plus(Money.of(FEE)));
        assertHealthy();
    }

    @Test
    void refusedWithdrawalReturnsEverything() {
        UserInfo user = wallets.create(1_000_000);
        bank.script(Wallets.linkToken(user.phone()), Script.fails("ACCOUNT_CLOSED"));

        String reference = withdraw(user, 500_000);
        awaitStatus(user, reference, Status.FAILED);

        assertThat(balance(user)).isEqualTo(Money.of(1_000_000));
        assertThat(queries.transaction(user.id(), reference).failureReason()).isNotBlank();
        Awaitility.await().untilAsserted(() -> assertThat(mail.sentTo(user.email()))
                .anyMatch(message -> message.getSubject().contains("Rút tiền không thành công")));
        assertHealthy();
    }

    /** Ngân hàng đã trừ tiền rồi mất kết nối: phải hỏi lại, không được coi là thất bại hay gửi lệnh thứ hai. */
    @Test
    void lostAnswerIsResolvedByAskingAgain() {
        UserInfo user = wallets.create(0);
        bank.script(Wallets.linkToken(user.phone()), Script.succeeds().withTrouble(0, 1));

        String reference = topUp(user, 200_000);
        awaitSent(reference);
        assertThat(status(user, reference)).isEqualTo(Status.PROCESSING);
        awaitStatus(user, reference, Status.SUCCEEDED);

        assertThat(bank.timesSent(reference)).isEqualTo(1);
        assertThat(balance(user)).isEqualTo(Money.of(200_000));
    }

    @Test
    void forgedOrWrongWebhooksChangeNothing() {
        UserInfo user = wallets.create(0);
        String reference = topUp(user, 100_000);
        awaitSent(reference);
        FakeBank.Webhook good = webhook(UUID.randomUUID().toString(), reference, 100_000, "SUCCEEDED", null);

        assertThat(post(new FakeBank.Webhook(good.timestamp(), "00".repeat(32), good.body()))).isEqualTo(401);
        assertThat(post(new FakeBank.Webhook(good.timestamp(), "không phải hex", good.body()))).isEqualTo(401);
        assertThat(post(new FakeBank.Webhook(good.timestamp(), good.signature(),
                good.body().replace("100000", "900000")))).isEqualTo(401);
        assertThat(post(bank.webhook(UUID.randomUUID().toString(), reference, 100_000, "SUCCEEDED", null,
                clock.instant().minusSeconds(301).getEpochSecond()))).isEqualTo(401);
        assertThat(post(webhook(UUID.randomUUID().toString(), reference, 900_000, "SUCCEEDED", null))).isEqualTo(204);

        assertThat(status(user, reference)).isEqualTo(Status.PROCESSING);
        assertThat(balance(user)).isEqualTo(Money.ZERO);
    }

    @Test
    void silentOrderGoesToReviewAndCanStillFinish() {
        UserInfo user = wallets.create(0);
        String reference = topUp(user, 100_000);
        awaitSent(reference);
        clock.advance(Duration.ofHours(25));
        Awaitility.await().untilAsserted(() -> assertThat(status(user, reference)).isEqualTo(Status.NEEDS_REVIEW));

        post(webhook(UUID.randomUUID().toString(), reference, 100_000, "SUCCEEDED", null));
        assertThat(status(user, reference)).isEqualTo(Status.SUCCEEDED);
        assertThat(balance(user)).isEqualTo(Money.of(100_000));
    }

    @Test
    void sameKeyCreatesOneOrder() {
        UserInfo user = wallets.create(1_000_000);
        var command = new BankTransferService.Command(user.id(), Money.of(100_000), Wallets.PIN,
                UUID.randomUUID().toString(), new Proof(null, null));
        assertThat(service.withdraw(command).reference()).isEqualTo(service.withdraw(command).reference());
        assertThat(balance(user)).isEqualTo(Money.of(900_000 - FEE));
        assertThatThrownBy(() -> service.topUp(command)).hasMessageContaining("đã được dùng");
        assertThatThrownBy(() -> withdraw(user, 900_000)).hasMessageContaining("không đủ");
        assertThatThrownBy(() -> withdraw(user, 9_999)).hasMessageContaining("10.000đ");
    }

    @Test
    void everyOrderEndsRightWhenTheBankMisbehaves() {
        Random random = new Random(7);
        Map<String, UserInfo> owners = new HashMap<>();
        Map<UserInfo, Money> expected = new HashMap<>();
        for (int i = 0; i < 40; i++) {
            UserInfo user = wallets.create(1_000_000);
            boolean succeeds = random.nextInt(4) > 0;
            boolean topUp = random.nextBoolean();
            bank.script(Wallets.linkToken(user.phone()),
                    (succeeds ? Script.succeeds() : Script.fails("INSUFFICIENT_FUNDS"))
                            .withTrouble(random.nextInt(3), random.nextInt(2)));
            owners.put(topUp ? topUp(user, 100_000) : withdraw(user, 100_000), user);
            expected.put(user, Money.of(!succeeds ? 1_000_000 : topUp ? 1_100_000 : 900_000 - FEE));
        }

        owners.forEach((reference, user) -> awaitStatus(user, reference, null));

        assertThat(expected).allSatisfy((user, money) -> assertThat(balance(user)).isEqualTo(money));
        assertHealthy();
    }

    @Test
    void reconciliationFindsEveryStatementErrorAndSettlesForgottenOrders() {
        // Đi tới giữa trưa hôm sau để mọi giao dịch nằm gọn trong một ngày.
        clock.advance(Duration.between(clock.instant(),
                VietnamTime.startOf(VietnamTime.today(clock).plusDays(1)).plus(Duration.ofHours(12))));
        LocalDate date = VietnamTime.today(clock);
        UserInfo user = wallets.create(0);
        List<String> done = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            String reference = topUp(user, 100_000);
            awaitSent(reference);
            post(webhook(UUID.randomUUID().toString(), reference, 100_000, "SUCCEEDED", null));
            done.add(reference);
        }
        String forgotten = topUp(user, 50_000);
        awaitSent(forgotten);
        String fine = done.get(0);
        String wrongAmount = done.get(1);
        String missing = done.get(2);
        String repeated = done.get(3);
        String extra = "BANK-" + UUID.randomUUID().toString().substring(0, 8);
        bank.statement(date, List.of(line(fine, 100_000), line(wrongAmount, 101_000), line(repeated, 100_000),
                line(repeated, 100_000), line(extra, 123_000), line(forgotten, 50_000)));

        assertThatThrownBy(() -> reconciliation.reconcile(date)).hasMessageContaining("ngày đã qua");
        clock.advance(Duration.ofDays(1));
        Reconciliation.Run run = reconciliation.reconcile(date);

        assertThat(run.status()).isEqualTo("DONE");
        assertThat(run.matchedCount()).isEqualTo(2);
        assertThat(run.autoSettledCount()).isEqualTo(1);
        assertThat(run.unbalancedJournals()).isZero();
        assertThat(run.driftedWallets()).isZero();
        assertThat(balance(user)).isEqualTo(Money.of(450_000));
        assertThat(mismatches(fine, wrongAmount, missing, repeated, extra, forgotten)).containsExactlyInAnyOrder(
                wrongAmount + " AMOUNT_DIFF OPEN", missing + " PAYHUB_ONLY WAITING",
                repeated + " DUPLICATE_LINE OPEN", extra + " BANK_ONLY OPEN");

        // Chạy lại không tạo sai lệch trùng.
        assertThat(reconciliation.reconcile(date).autoSettledCount()).isZero();
        assertThat(mismatches(wrongAmount, missing, repeated, extra)).hasSize(4);

        // Hôm sau vẫn không thấy thì thành sai lệch thật; thấy thì tự đóng.
        bank.statement(date.plusDays(1), List.of());
        clock.advance(Duration.ofDays(1));
        reconciliation.reconcile(date.plusDays(1));
        assertThat(mismatches(missing)).containsExactly(missing + " PAYHUB_ONLY OPEN");
        bank.statement(date.plusDays(2), List.of(line(missing, 100_000)));
        clock.advance(Duration.ofDays(1));
        reconciliation.reconcile(date.plusDays(2));
        assertThat(mismatches(missing)).containsExactly(missing + " PAYHUB_ONLY RESOLVED");
    }

    @Test
    void systemBalanceIsTheSameBeforeAndAfterClosingADay() {
        wallets.create(700_000);
        Money before = audit.systemBalance(SystemAccount.BANK_ESCROW);
        audit.closeDay(LocalDate.now(VietnamTime.ZONE).minusDays(1));
        audit.closeDay(LocalDate.now(VietnamTime.ZONE).minusDays(1));
        assertThat(audit.systemBalance(SystemAccount.BANK_ESCROW)).isEqualTo(before);
    }

    private List<String> mismatches(String... references) {
        return reconciliation.mismatches(1_000).stream()
                .filter(mismatch -> List.of(references).contains(mismatch.reference()))
                .map(BankTransferTest::describe)
                .toList();
    }

    private static String describe(Mismatch mismatch) {
        return mismatch.reference() + " " + mismatch.kind() + " " + mismatch.status();
    }

    private static String line(String reference, long amount) {
        return reference + ",DEBIT," + amount + ",2026-01-01T12:00:00+07:00";
    }

    private String topUp(UserInfo user, long amount) {
        return service.topUp(command(user, amount)).reference();
    }

    private String withdraw(UserInfo user, long amount) {
        return service.withdraw(command(user, amount)).reference();
    }

    private static BankTransferService.Command command(UserInfo user, long amount) {
        return new BankTransferService.Command(user.id(), Money.of(amount), Wallets.PIN, UUID.randomUUID().toString(),
                new Proof(null, null));
    }

    private void awaitSent(String reference) {
        Awaitility.await().until(() -> bank.order(reference) != null);
    }

    /** Tua đồng hồ để qua các khoảng chờ giữa hai lần hỏi. {@code expected} null nghĩa là kết quả nào cũng được. */
    private void awaitStatus(UserInfo user, String reference, Status expected) {
        Awaitility.await().atMost(Duration.ofSeconds(30)).until(() -> {
            Status status = status(user, reference);
            if (expected == null ? status == Status.SUCCEEDED || status == Status.FAILED : status == expected) {
                return true;
            }
            clock.advance(Duration.ofSeconds(10));
            return false;
        });
    }

    private FakeBank.Webhook webhook(String eventId, String reference, long amount, String status, String reason) {
        return bank.webhook(eventId, reference, amount, status, reason, clock.instant().getEpochSecond());
    }

    private int post(FakeBank.Webhook webhook) {
        return mvc.post().uri("/api/v1/webhooks/bank")
                .header("X-Bank-Timestamp", webhook.timestamp())
                .header("X-Bank-Signature", webhook.signature())
                .contentType(MediaType.APPLICATION_JSON)
                .content(webhook.body())
                .exchange().getResponse().getStatus();
    }

    private Status status(UserInfo user, String reference) {
        return queries.transaction(user.id(), reference).status();
    }

    private Money balance(UserInfo user) {
        return ledger.walletBalance(user.id());
    }

    private void assertHealthy() {
        LedgerAudit.Health health = audit.check();
        assertThat(health.unbalancedJournals()).isZero();
        assertThat(health.driftedWallets()).isZero();
    }
}
