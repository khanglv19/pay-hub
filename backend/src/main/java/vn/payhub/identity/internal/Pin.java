package vn.payhub.identity.internal;

import java.time.Instant;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "id_pins")
class Pin {

    static final int MAX_FAILURES = 5;

    @Id
    private Long userId;
    private String pinHash;
    private int failedCount;
    private Instant updatedAt;

    protected Pin() {
    }

    Pin(long userId, String pinHash, Instant now) {
        this.userId = userId;
        change(pinHash, now);
    }

    void change(String newHash, Instant now) {
        pinHash = newHash;
        failedCount = 0;
        updatedAt = now;
    }

    boolean locked() {
        return failedCount >= MAX_FAILURES;
    }

    int failed() {
        failedCount++;
        return MAX_FAILURES - failedCount;
    }

    void succeeded() {
        failedCount = 0;
    }

    String hash() {
        return pinHash;
    }
}
