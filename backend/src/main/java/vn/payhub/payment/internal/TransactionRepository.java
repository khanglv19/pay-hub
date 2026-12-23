package vn.payhub.payment.internal;

import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import vn.payhub.payment.TransactionType;

interface TransactionRepository extends JpaRepository<Transaction, Long> {

    @Query("""
            select t from Transaction t
            where (t.senderId = :userId or t.receiverId = :userId) and t.id < :before
            order by t.id desc""")
    List<Transaction> findPage(long userId, long before, Limit limit);

    Optional<Transaction> findByReference(String reference);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from Transaction t where t.reference = :reference")
    Optional<Transaction> lockByReference(String reference);

    int countByStatus(Transaction.Status status);

    @Query("""
            select t from Transaction t
            where (:text is null or t.reference = :text or t.senderAccount = :text or t.receiverAccount = :text)
              and (:type is null or t.type = :type)
              and (:status is null or t.status = :status)
              and (:userId is null or t.senderId = :userId or t.receiverId = :userId)
              and t.id < :before
            order by t.id desc""")
    List<Transaction> search(String text, TransactionType type, Transaction.Status status, Long userId, long before,
            Limit limit);

    @Query("""
            select t from Transaction t
            where t.reference = :reference and (t.senderId = :userId or t.receiverId = :userId)""")
    Optional<Transaction> findOwn(long userId, String reference);
}
