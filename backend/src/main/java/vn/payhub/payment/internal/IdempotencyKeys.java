package vn.payhub.payment.internal;

import java.util.Optional;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Repository
class IdempotencyKeys {

    record Stored(String requestHash, String transactionRef) {
    }

    private final JdbcClient jdbc;

    IdempotencyKeys(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Nếu một yêu cầu cùng khóa đang chạy, Oracle giữ câu INSERT này chờ yêu cầu kia commit hoặc rollback.
     *
     * @throws DuplicateKeyException nếu khóa đã được dùng cho một giao dịch thành công
     */
    @Transactional(propagation = Propagation.MANDATORY)
    void claim(long userId, String key, String requestHash, String transactionRef) {
        jdbc.sql("""
                INSERT INTO pm_idempotency_keys (user_id, idem_key, request_hash, transaction_ref)
                VALUES (:userId, :key, :requestHash, :transactionRef)""")
                .param("userId", userId)
                .param("key", key)
                .param("requestHash", requestHash)
                .param("transactionRef", transactionRef)
                .update();
    }

    Optional<Stored> find(long userId, String key) {
        return jdbc.sql("""
                SELECT request_hash, transaction_ref FROM pm_idempotency_keys
                WHERE user_id = :userId AND idem_key = :key""")
                .param("userId", userId)
                .param("key", key)
                .query(Stored.class)
                .optional();
    }
}
