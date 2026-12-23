package vn.banksim;

import java.security.SecureRandom;
import java.text.Normalizer;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Tài khoản ngân hàng và việc liên kết với ví. */
@Service
class Accounts {

    /** Tài khoản đảm bảo thanh toán của PayHub: tiền thật của khách nằm ở đây. */
    static final String ESCROW = "ESCROW-PAYHUB";
    /** Ngân hàng tưởng tượng, không trùng tên ngân hàng thật. */
    static final Map<String, String> BANKS = Map.of(
            "SONGHONG", "Ngân hàng Sông Hồng",
            "CUULONG", "Ngân hàng Cửu Long",
            "TRUONGSON", "Ngân hàng Trường Sơn");

    private static final Duration OTP_TTL = Duration.ofMinutes(5);
    private static final int MAX_ATTEMPTS = 5;
    private static final long OPENING_BALANCE = 50_000_000;

    record Account(String accountNo, String bankCode, String holderName, String phone, long balance) {
    }

    private record Link(String id, String accountNo, String otp, int attempts, java.time.OffsetDateTime expiresAt,
            String token) {
    }

    private final JdbcClient jdbc;
    private final JavaMailSender mail;
    private final SecureRandom random = new SecureRandom();

    Accounts(JdbcClient jdbc, JavaMailSender mail, BankProperties properties) {
        this.jdbc = jdbc;
        this.mail = mail;
        seed(ESCROW, "PAYHUB", "PAYHUB", "", properties.demo() ? 15_000_000 : 0);
        if (properties.demo()) {
            seedDemo("0010000001", "SONGHONG", "NGUYEN VAN AN", "0901000001");
            seedDemo("0020000002", "CUULONG", "TRAN THI BINH", "0901000002");
            seedDemo("0030000003", "TRUONGSON", "LE MINH CHI", "0901000003");
        }
    }

    private void seedDemo(String accountNo, String bankCode, String name, String phone) {
        if (seed(accountNo, bankCode, name, phone, OPENING_BALANCE)) {
            jdbc.sql("INSERT INTO links (id, account_no, otp, expires_at, token) VALUES (?, ?, '', ?, ?)")
                    .params(UUID.randomUUID().toString(), accountNo, Instant.now().atOffset(ZoneOffset.UTC),
                            "demo-link-" + phone)
                    .update();
        }
    }

    private boolean seed(String accountNo, String bankCode, String name, String phone, long balance) {
        if (jdbc.sql("SELECT COUNT(*) FROM accounts WHERE account_no = ?").param(accountNo).query(Integer.class)
                .single() > 0) {
            return false;
        }
        insert(accountNo, bankCode, name, phone, balance);
        return true;
    }

    private void insert(String accountNo, String bankCode, String name, String phone, long balance) {
        jdbc.sql("INSERT INTO accounts (account_no, bank_code, holder_name, phone, balance) VALUES (?, ?, ?, ?, ?)")
                .params(accountNo, bankCode, name, phone, balance)
                .update();
    }

    String open(String bankCode, String holderName, String phone) {
        if (!BANKS.containsKey(bankCode) || holderName.isBlank() || !phone.matches("0\\d{9}")) {
            throw new BankException(HttpStatus.BAD_REQUEST, "INVALID_ACCOUNT");
        }
        String accountNo = "9%09d".formatted(random.nextInt(1_000_000_000));
        insert(accountNo, bankCode, normalizeName(holderName), phone, OPENING_BALANCE);
        return accountNo;
    }

    List<Account> list() {
        return jdbc.sql("SELECT account_no, bank_code, holder_name, phone, balance FROM accounts ORDER BY account_no")
                .query(Account.class).list();
    }

    long escrowBalance() {
        return jdbc.sql("SELECT balance FROM accounts WHERE account_no = ?").param(ESCROW).query(Long.class).single();
    }

    /** Chỉ cho liên kết khi tên chủ tài khoản trùng tên trên ví, rồi gửi OTP tới số điện thoại đăng ký ở ngân hàng. */
    @Transactional
    String requestLink(String bankCode, String accountNo, String holderName) {
        Account account = jdbc.sql("""
                SELECT account_no, bank_code, holder_name, phone, balance FROM accounts
                WHERE account_no = ? AND bank_code = ?""")
                .params(accountNo, bankCode)
                .query(Account.class).optional()
                .orElseThrow(() -> new BankException(HttpStatus.UNPROCESSABLE_CONTENT, "ACCOUNT_NOT_FOUND"));
        if (!account.holderName().equals(normalizeName(holderName))) {
            throw new BankException(HttpStatus.UNPROCESSABLE_CONTENT, "NAME_MISMATCH");
        }
        String id = UUID.randomUUID().toString();
        String otp = "%06d".formatted(random.nextInt(1_000_000));
        jdbc.sql("INSERT INTO links (id, account_no, otp, expires_at) VALUES (?, ?, ?, ?)")
                .params(id, accountNo, otp, Instant.now().plus(OTP_TTL).atOffset(ZoneOffset.UTC))
                .update();
        SimpleMailMessage sms = new SimpleMailMessage();
        sms.setFrom("sms@bank.local");
        sms.setTo(account.phone() + "@sms.bank.local");
        sms.setSubject("SMS từ " + BANKS.get(bankCode));
        sms.setText("Mã liên kết tài khoản với ví PayHub: " + otp + ". Hiệu lực 5 phút.");
        mail.send(sms);
        return id;
    }

    @Transactional(noRollbackFor = BankException.class)
    String confirmLink(String id, String otp) {
        Link link = jdbc.sql("SELECT id, account_no, otp, attempts, expires_at, token FROM links WHERE id = ? FOR UPDATE")
                .param(id).query(Link.class).optional()
                .orElseThrow(() -> new BankException(HttpStatus.UNPROCESSABLE_CONTENT, "OTP_EXPIRED"));
        if (link.token() != null || link.attempts() >= MAX_ATTEMPTS
                || link.expiresAt().toInstant().isBefore(Instant.now())) {
            throw new BankException(HttpStatus.UNPROCESSABLE_CONTENT, "OTP_EXPIRED");
        }
        if (!link.otp().equals(otp)) {
            jdbc.sql("UPDATE links SET attempts = attempts + 1 WHERE id = ?").param(id).update();
            throw new BankException(HttpStatus.UNPROCESSABLE_CONTENT, "OTP_INCORRECT");
        }
        String token = UUID.randomUUID().toString().replace("-", "") + UUID.randomUUID().toString().replace("-", "");
        jdbc.sql("UPDATE links SET token = ? WHERE id = ?").params(token, id).update();
        return token;
    }

    @Transactional
    void unlink(String token) {
        jdbc.sql("DELETE FROM links WHERE token = ?").param(token).update();
    }

    String accountOf(String token) {
        return jdbc.sql("SELECT account_no FROM links WHERE token = ?").param(token).query(String.class).optional()
                .orElseThrow(() -> new BankException(HttpStatus.UNPROCESSABLE_CONTENT, "LINK_NOT_FOUND"));
    }

    /** Ngân hàng lưu tên không dấu, viết hoa. */
    static String normalizeName(String name) {
        return Normalizer.normalize(name, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .replace('đ', 'd').replace('Đ', 'D')
                .trim().replaceAll("\\s+", " ").toUpperCase(Locale.ROOT);
    }
}
