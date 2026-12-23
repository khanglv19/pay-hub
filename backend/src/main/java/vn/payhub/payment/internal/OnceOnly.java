package vn.payhub.payment.internal;

import java.util.function.Function;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import vn.payhub.shared.ApiException;
import vn.payhub.shared.DataCrypto;

/** Gửi lại cùng Idempotency-Key và cùng nội dung thì nhận lại giao dịch cũ, tiền chỉ trừ một lần. */
@Component
class OnceOnly {

    private final IdempotencyKeys idempotencyKeys;
    private final TransactionRepository transactions;
    private final TransactionTemplate transaction;
    private final References references;

    OnceOnly(IdempotencyKeys idempotencyKeys, TransactionRepository transactions, TransactionTemplate transaction,
            References references) {
        this.idempotencyKeys = idempotencyKeys;
        this.transactions = transactions;
        this.transaction = transaction;
        this.references = references;
    }

    /**
     * @param content nội dung yêu cầu, để phát hiện khóa bị dùng lại cho việc khác
     * @param work nhận mã giao dịch mới, chạy trong transaction cùng với việc giữ khóa
     */
    TransactionView run(long userId, String key, String content, Function<String, Transaction> work) {
        String requestHash = DataCrypto.sha256(content);
        try {
            return transaction.execute(status -> {
                String reference = references.newTransaction();
                idempotencyKeys.claim(userId, key, requestHash, reference);
                return work.apply(reference).viewedBy(userId);
            });
        } catch (DuplicateKeyException e) {
            return previousResult(userId, key, requestHash, e);
        }
    }

    private TransactionView previousResult(long userId, String key, String requestHash, DuplicateKeyException cause) {
        IdempotencyKeys.Stored stored = idempotencyKeys.find(userId, key).orElseThrow(() -> cause);
        if (!stored.requestHash().equals(requestHash)) {
            throw ApiException.unprocessable("IDEMPOTENCY_KEY_REUSED",
                    "Yêu cầu này đã được dùng cho một giao dịch khác. Vui lòng tạo giao dịch mới.");
        }
        return transactions.findOwn(userId, stored.transactionRef()).orElseThrow(() -> cause).viewedBy(userId);
    }
}
