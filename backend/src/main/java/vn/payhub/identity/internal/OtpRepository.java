package vn.payhub.identity.internal;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

interface OtpRepository extends JpaRepository<Otp, Long> {

    Optional<Otp> findFirstByUserIdAndPurposeOrderByIdDesc(long userId, Otp.Purpose purpose);
}
