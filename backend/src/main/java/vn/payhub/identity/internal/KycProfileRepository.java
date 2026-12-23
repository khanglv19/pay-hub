package vn.payhub.identity.internal;

import org.springframework.data.jpa.repository.JpaRepository;

interface KycProfileRepository extends JpaRepository<KycProfile, Long> {

    boolean existsByIdNumberHash(String idNumberHash);
}
