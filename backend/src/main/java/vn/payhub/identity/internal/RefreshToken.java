package vn.payhub.identity.internal;

import java.time.Duration;
import java.time.Instant;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;

/** Mỗi lần đăng nhập mở một "họ" token; mỗi lần làm mới thì token cũ được thay bằng token mới cùng họ. */
@Entity
@Table(name = "id_refresh_tokens")
class RefreshToken {

    /** Hai tab cùng làm mới một lúc là chuyện bình thường, không coi là token bị đánh cắp. */
    static final Duration REUSE_GRACE = Duration.ofSeconds(10);

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "id_refresh_tokens_seq")
    @SequenceGenerator(name = "id_refresh_tokens_seq", sequenceName = "id_refresh_tokens_seq")
    private Long id;
    private Long userId;
    private String familyId;
    private String tokenHash;
    private Instant expiresAt;
    private Instant rotatedAt;
    private Instant revokedAt;

    protected RefreshToken() {
    }

    RefreshToken(long userId, String familyId, String tokenHash, Instant expiresAt) {
        this.userId = userId;
        this.familyId = familyId;
        this.tokenHash = tokenHash;
        this.expiresAt = expiresAt;
    }

    boolean valid(Instant now) {
        return revokedAt == null && now.isBefore(expiresAt);
    }

    boolean reused(Instant now) {
        return rotatedAt != null && now.isAfter(rotatedAt.plus(REUSE_GRACE));
    }

    void rotate(Instant now) {
        if (rotatedAt == null) {
            rotatedAt = now;
        }
    }

    long userId() {
        return userId;
    }

    String familyId() {
        return familyId;
    }
}
