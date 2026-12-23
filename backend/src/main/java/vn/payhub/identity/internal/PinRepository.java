package vn.payhub.identity.internal;

import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

interface PinRepository extends JpaRepository<Pin, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Pin p where p.userId = :userId")
    Optional<Pin> lockByUserId(long userId);
}
