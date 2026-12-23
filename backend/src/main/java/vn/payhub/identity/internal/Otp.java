package vn.payhub.identity.internal;

import java.time.Duration;
import java.time.Instant;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;

@Entity
@Table(name = "id_otps")
class Otp {

    enum Purpose {
        VERIFY_EMAIL, RESET_PIN, RESET_PASSWORD, STEP_UP
    }

    static final Duration TTL = Duration.ofMinutes(5);
    static final Duration RESEND_AFTER = Duration.ofSeconds(60);
    static final int MAX_ATTEMPTS = 5;

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "id_otps_seq")
    @SequenceGenerator(name = "id_otps_seq", sequenceName = "id_otps_seq")
    private Long id;
    private Long userId;
    @Enumerated(EnumType.STRING)
    private Purpose purpose;
    private String codeHash;
    private int attempts;
    private Instant createdAt;
    private Instant expiresAt;
    private Instant consumedAt;

    protected Otp() {
    }

    Otp(long userId, Purpose purpose, String codeHash, Instant now) {
        this.userId = userId;
        this.purpose = purpose;
        this.codeHash = codeHash;
        this.createdAt = now;
        this.expiresAt = now.plus(TTL);
    }

    boolean canResend(Instant now) {
        return consumedAt != null || !now.isBefore(createdAt.plus(RESEND_AFTER));
    }

    boolean usable(Instant now) {
        return consumedAt == null && attempts < MAX_ATTEMPTS && now.isBefore(expiresAt);
    }

    void attempted() {
        attempts++;
    }

    void consume(Instant now) {
        consumedAt = now;
    }

    String codeHash() {
        return codeHash;
    }
}
