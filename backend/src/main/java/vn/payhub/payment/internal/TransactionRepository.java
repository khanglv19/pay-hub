package vn.payhub.payment.internal;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface TransactionRepository extends JpaRepository<Transaction, Long> {

    @Query("""
            select t from Transaction t
            where (t.senderId = :userId or t.receiverId = :userId) and t.id < :before
            order by t.id desc""")
    List<Transaction> findPage(long userId, long before, Limit limit);

    Optional<Transaction> findByReference(String reference);

    @Query("""
            select t from Transaction t
            where t.reference = :reference and (t.senderId = :userId or t.receiverId = :userId)""")
    Optional<Transaction> findOwn(long userId, String reference);
}
