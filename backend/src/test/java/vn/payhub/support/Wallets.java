package vn.payhub.support;

import java.time.Clock;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

import vn.payhub.bankgateway.BankGateway;
import vn.payhub.identity.StepUps;
import vn.payhub.identity.UserDirectory;
import vn.payhub.identity.UserInfo;
import vn.payhub.identity.UserProvisioning;
import vn.payhub.identity.UserProvisioning.NewUser;
import vn.payhub.ledger.AccountRef;
import vn.payhub.ledger.AccountRef.SystemAccount;
import vn.payhub.ledger.JournalRequest;
import vn.payhub.ledger.Ledger;
import vn.payhub.shared.Money;

/** Tạo ví có tiền, đã liên kết ngân hàng cho test. Mỗi ví là một người mới nên các test không ảnh hưởng nhau. */
public class Wallets {

    public static final String PASSWORD = "Test@12345";
    public static final String PIN = "246810";

    private final AtomicInteger counter = new AtomicInteger();

    @Autowired
    private UserProvisioning provisioning;
    @Autowired
    private UserDirectory users;
    @Autowired
    private Ledger ledger;
    @Autowired
    private BankGateway bank;
    @Autowired
    private JdbcClient jdbc;
    @Autowired
    private Clock clock;
    @Autowired
    private TransactionTemplate transaction;

    public static String linkToken(String phone) {
        return "token-" + phone;
    }

    public String nextPhone() {
        return "09%08d".formatted(counter.incrementAndGet());
    }

    /** Một lần xác thực tăng cường đã xong, đi tắt qua OTP. */
    public String stepUp(UserInfo user, String type, String target, long amount) {
        String id = UUID.randomUUID().toString();
        jdbc.sql("INSERT INTO id_step_ups (id, user_id, action, created_at, verified_at) VALUES (?, ?, ?, ?, ?)")
                .params(id, user.id(), StepUps.action(type, target, amount), clock.instant().atOffset(ZoneOffset.UTC),
                        clock.instant().atOffset(ZoneOffset.UTC))
                .update();
        return id;
    }

    public UserInfo create(long balance) {
        String phone = nextPhone();
        return transaction.execute(status -> {
            long id = provisioning.createActiveUser(
                    new NewUser(phone, phone + "@test.local", "NGUYỄN VĂN " + phone.substring(6), PASSWORD, PIN));
            bank.provisionLink(id, "SONGHONG", phone, linkToken(phone));
            if (balance > 0) {
                ledger.post(JournalRequest.of("TEST-OPENING-" + id, "TOP_UP")
                        .debit(SystemAccount.BANK_ESCROW, Money.of(balance))
                        .credit(AccountRef.wallet(id), Money.of(balance))
                        .build());
            }
            return users.get(id);
        });
    }
}
