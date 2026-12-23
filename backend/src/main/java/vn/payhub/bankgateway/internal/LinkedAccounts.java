package vn.payhub.bankgateway.internal;

import java.sql.Types;
import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import vn.payhub.bankgateway.LinkedAccount;
import vn.payhub.bankgateway.internal.BankClient.BankRejectedException;
import vn.payhub.bankgateway.internal.BankClient.BankUnavailableException;
import vn.payhub.identity.UserActivation;
import vn.payhub.identity.UserDirectory;
import vn.payhub.identity.UserInfo;
import vn.payhub.shared.ApiException;
import vn.payhub.shared.DataCrypto;
import vn.payhub.shared.RateLimiter;

/** Liên kết tài khoản ngân hàng chính chủ. Lời gọi ngân hàng luôn nằm ngoài transaction Oracle. */
@Service
class LinkedAccounts {

    record LinkRequested(String requestId, String accountMasked) {
    }

    private record PendingLink(String id, String bankLinkId, String bankCode, String bankName, String accountMasked,
            String accountHash) {
    }

    private final JdbcClient jdbc;
    private final BankClient bank;
    private final UserDirectory users;
    private final UserActivation activation;
    private final DataCrypto crypto;
    private final RateLimiter rateLimiter;
    private final TransactionTemplate transaction;
    private final Clock clock;

    LinkedAccounts(JdbcClient jdbc, BankClient bank, UserDirectory users, UserActivation activation, DataCrypto crypto,
            RateLimiter rateLimiter, TransactionTemplate transaction, Clock clock) {
        this.jdbc = jdbc;
        this.bank = bank;
        this.users = users;
        this.activation = activation;
        this.crypto = crypto;
        this.rateLimiter = rateLimiter;
        this.transaction = transaction;
        this.clock = clock;
    }

    Map<String, String> banks() {
        return askBank(bank::banks);
    }

    Optional<LinkedAccount> find(long userId) {
        return jdbc.sql("""
                SELECT id, bank_code, bank_name, account_masked FROM bk_linked_accounts
                WHERE user_id = :userId AND status = 'ACTIVE'""")
                .param("userId", userId)
                .query(LinkedAccount.class)
                .optional();
    }

    LinkRequested request(long userId, String bankCode, String accountNo) {
        rateLimiter.check("link:" + userId, 5, Duration.ofMinutes(5));
        UserInfo user = users.get(userId);
        if (!user.active() && !user.awaitingLink()) {
            throw ApiException.conflict("WRONG_STEP", "Bạn cần xác minh danh tính và tạo mã PIN trước.");
        }
        requireNothingPending(userId);
        String bankName = banks().get(bankCode);
        if (bankName == null) {
            throw ApiException.badRequest("UNKNOWN_BANK", "PayHub chưa hỗ trợ ngân hàng này.");
        }
        String bankLinkId = askBank(() -> bank.requestLink(bankCode, accountNo, user.fullName()));
        String requestId = UUID.randomUUID().toString();
        String masked = mask(accountNo);
        jdbc.sql("""
                INSERT INTO bk_link_requests
                  (id, user_id, bank_link_id, bank_code, bank_name, account_masked, account_hash, created_at)
                VALUES (:id, :userId, :bankLinkId, :bankCode, :bankName, :masked, :hash, :now)""")
                .param("id", requestId)
                .param("userId", userId)
                .param("bankLinkId", bankLinkId)
                .param("bankCode", bankCode)
                .param("bankName", bankName)
                .param("masked", masked)
                .param("hash", hash(bankCode, accountNo))
                .param("now", now(), Types.TIMESTAMP_WITH_TIMEZONE)
                .update();
        return new LinkRequested(requestId, masked);
    }

    void confirm(long userId, String requestId, String otp) {
        PendingLink pending = jdbc.sql("""
                SELECT id, bank_link_id, bank_code, bank_name, account_masked, account_hash FROM bk_link_requests
                WHERE id = :id AND user_id = :userId""")
                .param("id", requestId)
                .param("userId", userId)
                .query(PendingLink.class)
                .optional()
                .orElseThrow(() -> ApiException.notFound("LINK_REQUEST_NOT_FOUND", "Yêu cầu liên kết không còn hiệu lực."));
        String token = askBank(() -> bank.confirmLink(pending.bankLinkId(), otp));
        transaction.executeWithoutResult(status -> {
            requireNothingPending(userId);
            save(userId, pending.bankCode(), pending.bankName(), pending.accountMasked(), pending.accountHash(), token);
            jdbc.sql("DELETE FROM bk_link_requests WHERE id = :id").param("id", requestId).update();
            activation.bankLinked(userId);
        });
    }

    void provision(long userId, String bankCode, String bankName, String accountNo, String token) {
        save(userId, bankCode, bankName, mask(accountNo), hash(bankCode, accountNo), token);
    }

    String token(long linkedAccountId) {
        return crypto.decrypt(jdbc.sql("SELECT link_token_enc FROM bk_linked_accounts WHERE id = :id")
                .param("id", linkedAccountId).query(String.class).single());
    }

    private void save(long userId, String bankCode, String bankName, String masked, String hash, String token) {
        jdbc.sql("UPDATE bk_linked_accounts SET status = 'REPLACED' WHERE user_id = :userId AND status = 'ACTIVE'")
                .param("userId", userId).update();
        try {
            jdbc.sql("""
                    INSERT INTO bk_linked_accounts
                      (id, user_id, bank_code, bank_name, account_masked, account_hash, link_token_enc, created_at)
                    VALUES (bk_linked_accounts_seq.NEXTVAL, :userId, :bankCode, :bankName, :masked, :hash, :token, :now)""")
                    .param("userId", userId)
                    .param("bankCode", bankCode)
                    .param("bankName", bankName)
                    .param("masked", masked)
                    .param("hash", hash)
                    .param("token", crypto.encrypt(token))
                    .param("now", now(), Types.TIMESTAMP_WITH_TIMEZONE)
                    .update();
        } catch (DuplicateKeyException e) {
            throw ApiException.conflict("ACCOUNT_LINKED", "Tài khoản ngân hàng này đã liên kết với một ví khác.");
        }
    }

    private void requireNothingPending(long userId) {
        int pending = jdbc.sql("""
                SELECT COUNT(*) FROM bk_requests r JOIN bk_linked_accounts a ON a.id = r.linked_account_id
                WHERE a.user_id = :userId AND r.status IN ('PENDING', 'NEEDS_REVIEW')""")
                .param("userId", userId).query(Integer.class).single();
        if (pending > 0) {
            throw ApiException.conflict("ORDERS_PENDING",
                    "Bạn còn lệnh nạp hoặc rút đang xử lý. Đợi xong rồi hãy đổi ngân hàng.");
        }
    }

    private static <T> T askBank(java.util.function.Supplier<T> call) {
        try {
            return call.get();
        } catch (BankRejectedException e) {
            throw ApiException.unprocessable(e.code(), switch (e.code()) {
                case "ACCOUNT_NOT_FOUND" -> "Ngân hàng không tìm thấy số tài khoản này.";
                case "NAME_MISMATCH" -> "Tên chủ tài khoản không trùng với tên đã xác minh trên ví.";
                case "OTP_INCORRECT" -> "Mã không đúng.";
                case "OTP_EXPIRED" -> "Mã đã hết hiệu lực, vui lòng liên kết lại từ đầu.";
                default -> "Ngân hàng từ chối yêu cầu này.";
            });
        } catch (BankUnavailableException e) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "BANK_UNAVAILABLE",
                    "Ngân hàng chưa trả lời, vui lòng thử lại sau ít phút.");
        }
    }

    private String hash(String bankCode, String accountNo) {
        return crypto.hmac("bank-account:" + bankCode + ":" + accountNo);
    }

    static String mask(String accountNo) {
        return "*".repeat(Math.max(0, accountNo.length() - 4)) + accountNo.substring(Math.max(0, accountNo.length() - 4));
    }

    private OffsetDateTime now() {
        return clock.instant().atOffset(ZoneOffset.UTC);
    }
}
