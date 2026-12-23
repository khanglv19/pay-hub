package vn.payhub.payment.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.awaitility.Awaitility;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

import vn.payhub.identity.UserInfo;
import vn.payhub.ledger.Ledger;
import vn.payhub.shared.ApiException;
import vn.payhub.shared.Money;
import vn.payhub.support.IntegrationTest;
import vn.payhub.support.RecordingMailSender;
import vn.payhub.support.Wallets;

@IntegrationTest
class TransferTest {

    @Autowired
    TransferService transfers;
    @Autowired
    PaymentQueries queries;
    @Autowired
    Ledger ledger;
    @Autowired
    Wallets wallets;
    @Autowired
    JdbcClient jdbc;
    @Autowired
    RecordingMailSender mail;

    @Test
    void hundredThreadsCannotOverdrawOneWallet() throws Exception {
        UserInfo sender = wallets.create(1_000_000);
        UserInfo receiver = wallets.create(0);

        List<String> results = together(100, i -> () -> transfer(sender, receiver, 20_000, newKey()));

        assertThat(results).filteredOn("OK"::equals).hasSize(50);
        assertThat(results).filteredOn("INSUFFICIENT_FUNDS"::equals).hasSize(50);
        assertThat(balance(sender)).isEqualTo(Money.ZERO);
        assertThat(balance(receiver)).isEqualTo(Money.of(1_000_000));
        assertLedgerConsistent();
    }

    @Test
    void sameRequestSentTwentyTimesAtOnceIsChargedOnce() throws Exception {
        UserInfo sender = wallets.create(1_000_000);
        UserInfo receiver = wallets.create(0);
        String key = newKey();

        List<String> references = together(20, i -> () -> transfers.transfer(
                command(sender, receiver, 100_000, key)).reference());

        assertThat(references).hasSize(20).containsOnly(references.getFirst());
        assertThat(balance(sender)).isEqualTo(Money.of(900_000));
        assertThat(balance(receiver)).isEqualTo(Money.of(100_000));
        assertLedgerConsistent();
    }

    @Test
    void oppositeTransfersDoNotDeadlock() throws Exception {
        UserInfo a = wallets.create(1_000_000);
        UserInfo b = wallets.create(1_000_000);

        List<String> results = together(60, i -> () -> i % 2 == 0
                ? transfer(a, b, 10_000, newKey())
                : transfer(b, a, 10_000, newKey()));

        assertThat(results).containsOnly("OK");
        assertThat(balance(a)).isEqualTo(Money.of(1_000_000));
        assertThat(balance(b)).isEqualTo(Money.of(1_000_000));
        assertLedgerConsistent();
    }

    @Test
    void reusedKeyWithDifferentContentIsRejected() {
        UserInfo sender = wallets.create(1_000_000);
        UserInfo receiver = wallets.create(0);
        String key = newKey();

        assertThat(transfer(sender, receiver, 10_000, key)).isEqualTo("OK");
        assertThat(transfer(sender, receiver, 20_000, key)).isEqualTo("IDEMPOTENCY_KEY_REUSED");
        assertThat(balance(sender)).isEqualTo(Money.of(990_000));
    }

    @Test
    void failedTransferLeavesNoTraceAndKeyCanBeUsedAgain() {
        UserInfo sender = wallets.create(5_000);
        UserInfo receiver = wallets.create(0);
        UserInfo friend = wallets.create(100_000);
        String key = newKey();

        assertThat(transfer(sender, receiver, 10_000, key)).isEqualTo("INSUFFICIENT_FUNDS");
        assertThat(queries.history(sender.id(), null, 10).items()).isEmpty();
        assertThat(queries.wallet(sender.id()).monthlyUsed()).isEqualTo(Money.ZERO);

        transfer(friend, sender, 10_000, newKey());
        assertThat(transfer(sender, receiver, 10_000, key)).isEqualTo("OK");
        assertThat(balance(sender)).isEqualTo(Money.of(5_000));
    }

    @Test
    void enforcesBusinessRules() {
        UserInfo sender = wallets.create(200_000_000);
        UserInfo receiver = wallets.create(0);

        assertThat(transfer(sender, receiver, 999, newKey())).isEqualTo("AMOUNT_TOO_SMALL");
        assertThat(transfer(sender, sender, 10_000, newKey())).isEqualTo("SELF_TRANSFER");
        assertThat(strongTransfer(sender, receiver, 60_000_000)).isEqualTo("OK");
        assertThat(transfer(sender, receiver, 40_000_001, newKey())).isEqualTo("MONTHLY_LIMIT_EXCEEDED");
        assertThat(strongTransfer(sender, receiver, 40_000_000)).isEqualTo("OK");
        assertThatThrownBy(() -> transfers.transfer(new TransferService.Command(sender.id(), "0899999999",
                Money.of(10_000), null, Wallets.PIN, newKey(), new Proof(null, null)))).hasMessageContaining("chưa có ví");
    }

    @Test
    void fifthWrongPinLocksEvenTheRightOne() {
        UserInfo sender = wallets.create(100_000);
        UserInfo receiver = wallets.create(0);

        for (int i = 0; i < 4; i++) {
            assertThat(transferWithPin(sender, receiver, "000000")).isEqualTo("PIN_INCORRECT");
        }
        assertThat(transferWithPin(sender, receiver, "000000")).isEqualTo("PIN_LOCKED");
        assertThat(transferWithPin(sender, receiver, Wallets.PIN)).isEqualTo("PIN_LOCKED");
        assertThat(balance(sender)).isEqualTo(Money.of(100_000));
    }

    @Test
    void historyPagesThroughEverythingOnce() {
        UserInfo sender = wallets.create(100_000);
        UserInfo receiver = wallets.create(0);
        for (int i = 1; i <= 5; i++) {
            transfer(sender, receiver, i * 1_000, newKey());
        }

        PaymentQueries.TransactionPage first = queries.history(receiver.id(), null, 3);
        PaymentQueries.TransactionPage second = queries.history(receiver.id(), first.next(), 3);

        assertThat(first.items()).extracting(TransactionView::amount)
                .containsExactly(Money.of(5_000), Money.of(4_000), Money.of(3_000));
        assertThat(second.items()).extracting(TransactionView::amount)
                .containsExactly(Money.of(2_000), Money.of(1_000));
        assertThat(second.next()).isNull();
        assertThat(first.items()).extracting(TransactionView::direction).containsOnly("IN");
    }

    @Test
    void strangerCannotReadTransaction() {
        UserInfo sender = wallets.create(100_000);
        UserInfo receiver = wallets.create(0);
        UserInfo stranger = wallets.create(0);
        String reference = transfers.transfer(command(sender, receiver, 10_000, newKey())).reference();

        assertThat(queries.transaction(receiver.id(), reference).direction()).isEqualTo("IN");
        assertThatThrownBy(() -> queries.transaction(stranger.id(), reference)).isInstanceOf(ApiException.class);
    }

    @Test
    void mailFailureKeepsTheEventAndDoesNotTouchTheMoney() {
        UserInfo sender = wallets.create(100_000);
        UserInfo receiver = wallets.create(0);
        mail.failFor(receiver.email());

        String reference = transfers.transfer(command(sender, receiver, 10_000, newKey())).reference();

        Awaitility.await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
            assertThat(mail.sentTo(sender.email())).hasSize(1);
            assertThat(eventStatuses(reference)).containsExactlyInAnyOrder("COMPLETED", "FAILED");
        });
        assertThat(balance(receiver)).isEqualTo(Money.of(10_000));
    }

    private List<String> eventStatuses(String reference) {
        return jdbc.sql("SELECT status FROM event_publication WHERE serialized_event LIKE :pattern")
                .param("pattern", "%" + reference + "%")
                .query(String.class)
                .list();
    }

    /** Tổng Nợ bằng tổng Có, và số dư từng ví đúng bằng tổng các dòng sổ của nó. */
    private void assertLedgerConsistent() {
        assertThat(jdbc.sql("""
                SELECT COUNT(*) FROM (
                  SELECT journal_id FROM lg_entries GROUP BY journal_id
                  HAVING SUM(CASE side WHEN 'D' THEN amount ELSE -amount END) <> 0)""")
                .query(Integer.class).single()).isZero();
        assertThat(jdbc.sql("""
                SELECT COUNT(*) FROM lg_accounts a
                WHERE a.account_type = 'USER_WALLET' AND a.balance <> (
                  SELECT NVL(SUM(CASE e.side WHEN 'C' THEN e.amount ELSE -e.amount END), 0)
                  FROM lg_entries e WHERE e.account_id = a.id)""")
                .query(Integer.class).single()).isZero();
    }

    private Money balance(UserInfo user) {
        return ledger.walletBalance(user.id());
    }

    private String transfer(UserInfo from, UserInfo to, long amount, String key) {
        return outcome(command(from, to, amount, key));
    }

    private String strongTransfer(UserInfo from, UserInfo to, long amount) {
        String stepUp = wallets.stepUp(from, "TRANSFER", to.phone(), amount);
        return outcome(new TransferService.Command(from.id(), to.phone(), Money.of(amount), null, Wallets.PIN, newKey(),
                new Proof(stepUp, null)));
    }

    private String transferWithPin(UserInfo from, UserInfo to, String pin) {
        return outcome(new TransferService.Command(from.id(), to.phone(), Money.of(10_000), null, pin, newKey(),
                new Proof(null, null)));
    }

    private String outcome(TransferService.Command command) {
        try {
            transfers.transfer(command);
            return "OK";
        } catch (ApiException e) {
            return e.code();
        }
    }

    private static TransferService.Command command(UserInfo from, UserInfo to, long amount, String key) {
        return new TransferService.Command(from.id(), to.phone(), Money.of(amount), "test", Wallets.PIN, key,
                new Proof(null, null));
    }

    private static String newKey() {
        return UUID.randomUUID().toString();
    }

    private interface Job {
        Callable<String> create(int index);
    }

    /** Cho mọi luồng chờ ở vạch xuất phát rồi chạy cùng lúc. */
    private static List<String> together(int threads, Job job) throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        List<Future<String>> futures = new ArrayList<>();
        try (var executor = Executors.newFixedThreadPool(threads)) {
            for (int i = 0; i < threads; i++) {
                Callable<String> task = job.create(i);
                futures.add(executor.submit(() -> {
                    start.await();
                    return task.call();
                }));
            }
            start.countDown();
            List<String> results = new ArrayList<>();
            for (Future<String> future : futures) {
                results.add(future.get());
            }
            return results;
        }
    }
}
