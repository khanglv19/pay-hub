package vn.payhub.demo;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import vn.payhub.identity.UserDirectory;
import vn.payhub.identity.UserProvisioning;
import vn.payhub.identity.UserProvisioning.NewUser;
import vn.payhub.ledger.AccountRef;
import vn.payhub.ledger.AccountRef.SystemAccount;
import vn.payhub.ledger.JournalRequest;
import vn.payhub.ledger.Ledger;
import vn.payhub.shared.Money;

/** Ba ví mẫu có sẵn 5.000.000đ, ghi sổ như một lần nạp từ ngân hàng. */
@Component
@Profile("demo")
class DemoData implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoData.class);
    private static final String PASSWORD = "Demo@12345";
    private static final String PIN = "246810";
    private static final Money OPENING_BALANCE = Money.of(5_000_000);
    private static final List<NewUser> USERS = List.of(
            new NewUser("0901000001", "an@payhub.local", "NGUYỄN VĂN AN", PASSWORD, PIN),
            new NewUser("0901000002", "binh@payhub.local", "TRẦN THỊ BÌNH", PASSWORD, PIN),
            new NewUser("0901000003", "chi@payhub.local", "LÊ MINH CHI", PASSWORD, PIN));

    private final UserDirectory users;
    private final UserProvisioning provisioning;
    private final Ledger ledger;

    DemoData(UserDirectory users, UserProvisioning provisioning, Ledger ledger) {
        this.users = users;
        this.provisioning = provisioning;
        this.ledger = ledger;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        for (NewUser user : USERS) {
            if (users.findActiveByPhone(user.phone()).isPresent()) {
                continue;
            }
            long userId = provisioning.createActiveUser(user);
            ledger.post(JournalRequest.of("DEMO-OPENING-" + userId, "TOP_UP")
                    .debit(SystemAccount.BANK_ESCROW, OPENING_BALANCE)
                    .credit(AccountRef.wallet(userId), OPENING_BALANCE)
                    .build());
            log.info("Đã tạo ví mẫu {}", user.phone());
        }
    }
}
