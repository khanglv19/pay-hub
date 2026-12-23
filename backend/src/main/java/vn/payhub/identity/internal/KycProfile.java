package vn.payhub.identity.internal;

import java.time.Instant;
import java.time.LocalDate;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;

import org.springframework.data.domain.Persistable;

@Entity
@Table(name = "id_kyc_profiles")
class KycProfile implements Persistable<Long> {

    @Id
    private Long userId;
    private String fullName;
    private LocalDate dateOfBirth;
    private String idNumberEnc;
    private String idNumberHash;
    private Instant verifiedAt;

    protected KycProfile() {
    }

    KycProfile(long userId, String fullName, LocalDate dateOfBirth, String idNumberEnc, String idNumberHash,
            Instant verifiedAt) {
        this.userId = userId;
        this.fullName = fullName;
        this.dateOfBirth = dateOfBirth;
        this.idNumberEnc = idNumberEnc;
        this.idNumberHash = idNumberHash;
        this.verifiedAt = verifiedAt;
    }

    @Override
    public Long getId() {
        return userId;
    }

    /** Hồ sơ chỉ được tạo một lần, không sửa; save luôn là INSERT. */
    @Override
    @Transient
    public boolean isNew() {
        return true;
    }
}
