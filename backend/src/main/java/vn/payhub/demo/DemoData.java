package vn.payhub.demo;

import java.util.List;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import vn.payhub.backoffice.StaffProvisioning;
import vn.payhub.backoffice.StaffRole;
import vn.payhub.bankgateway.BankGateway;
import vn.payhub.identity.UserDirectory;
import vn.payhub.identity.UserInfo;
import vn.payhub.identity.UserProvisioning;
import vn.payhub.identity.UserProvisioning.NewUser;
import vn.payhub.ledger.AccountRef;
import vn.payhub.ledger.AccountRef.SystemAccount;
import vn.payhub.ledger.JournalRequest;
import vn.payhub.ledger.Ledger;
import vn.payhub.shared.Money;

/** Bốn nhân viên và ba ví mẫu. Ví có sẵn 5.000.000đ và đã liên kết ngân hàng, tiền ghi sổ như một lần nạp từ ngân hàng. */
@Component
@Profile("demo")
class DemoData implements ApplicationRunner {

    private record DemoUser(NewUser user, String bankCode, String accountNo) {
    }

    private static final Logger log = LoggerFactory.getLogger(DemoData.class);
    private static final String PASSWORD = "Demo@12345";
    private static final String PIN = "246810";
    private static final Money OPENING_BALANCE = Money.of(5_000_000);
    private static final List<DemoUser> USERS = List.of(
            new DemoUser(new NewUser("0901000001", "an@payhub.local", "NGUYỄN VĂN AN", PASSWORD, PIN), "SONGHONG",
                    "0010000001"),
            new DemoUser(new NewUser("0901000002", "binh@payhub.local", "TRẦN THỊ BÌNH", PASSWORD, PIN), "CUULONG",
                    "0020000002"),
            new DemoUser(new NewUser("0901000003", "chi@payhub.local", "LÊ MINH CHI", PASSWORD, PIN), "TRUONGSON",
                    "0030000003"));

    private final UserDirectory users;
    private final UserProvisioning provisioning;
    private final Ledger ledger;
    private final BankGateway bank;
    private final StaffProvisioning staff;
    private final int loadWallets;

    DemoData(UserDirectory users, UserProvisioning provisioning, Ledger ledger, BankGateway bank, StaffProvisioning staff,
            @Value("${payhub.demo.load-wallets:0}") int loadWallets) {
        this.users = users;
        this.provisioning = provisioning;
        this.ledger = ledger;
        this.bank = bank;
        this.staff = staff;
        this.loadWallets = loadWallets;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        staff.createIfMissing("admin", "Hoàng Quản Trị", PASSWORD, StaffRole.ADMIN);
        staff.createIfMissing("ketoan1", "Vũ Kế Toán", PASSWORD, StaffRole.ACCOUNTANT);
        staff.createIfMissing("ketoan2", "Đặng Kế Toán", PASSWORD, StaffRole.ACCOUNTANT);
        staff.createIfMissing("hotro", "Bùi Hỗ Trợ", PASSWORD, StaffRole.SUPPORT);
        for (DemoUser demo : USERS) {
            NewUser user = demo.user();
            Optional<UserInfo> existing = users.findActiveByPhone(user.phone());
            long userId = existing.map(UserInfo::id).orElseGet(() -> provisioning.createActiveUser(user));
            if (bank.linkedAccount(userId).isEmpty()) {
                // Ngân hàng giả lập có sẵn đúng các tài khoản và token này.
                bank.provisionLink(userId, demo.bankCode(), demo.accountNo(), "demo-link-" + user.phone());
            }
            if (existing.isEmpty()) {
                openBalance(userId);
                log.info("Đã tạo ví mẫu {}", user.phone());
            }
        }
        createLoadWallets();
    }

    /** Ví chỉ để thử tải (tools/load-test.ts), không liên kết ngân hàng. Mặc định không tạo. */
    private void createLoadWallets() {
        for (int i = 1; i <= loadWallets; i++) {
            String phone = "0980%06d".formatted(i);
            if (users.findActiveByPhone(phone).isEmpty()) {
                openBalance(provisioning.createActiveUser(
                        new NewUser(phone, phone + "@payhub.local", "VÍ THỬ TẢI " + i, PASSWORD, PIN)));
            }
        }
    }

    private void openBalance(long userId) {
        ledger.post(JournalRequest.of("DEMO-OPENING-" + userId, "TOP_UP")
                .debit(SystemAccount.BANK_ESCROW, OPENING_BALANCE)
                .credit(AccountRef.wallet(userId), OPENING_BALANCE)
                .build());
    }
}
