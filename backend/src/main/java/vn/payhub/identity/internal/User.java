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

import vn.payhub.identity.UserInfo;

@Entity
@Table(name = "id_users")
class User {

    enum Status {
        PENDING_EMAIL, PENDING_KYC, PENDING_PIN, PENDING_LINK, ACTIVE, LOCKED
    }

    static final int MAX_FAILED_LOGINS = 5;
    static final Duration LOGIN_LOCK = Duration.ofMinutes(15);

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "id_users_seq")
    @SequenceGenerator(name = "id_users_seq", sequenceName = "id_users_seq")
    private Long id;
    private String phone;
    private String email;
    private String passwordHash;
    private String fullName;
    @Enumerated(EnumType.STRING)
    private Status status;
    private int failedLogins;
    private Instant loginLockedUntil;
    private Instant createdAt;

    protected User() {
    }

    User(String phone, Instant now) {
        this.phone = phone;
        this.status = Status.PENDING_EMAIL;
        this.createdAt = now;
    }

    /** Dùng cho cả đăng ký mới và đăng ký lại khi email trước chưa được xác minh. */
    void setCredentials(String email, String passwordHash, String fullName) {
        requireStatus(Status.PENDING_EMAIL);
        this.email = email;
        this.passwordHash = passwordHash;
        this.fullName = fullName;
        this.failedLogins = 0;
        this.loginLockedUntil = null;
    }

    void emailVerified() {
        requireStatus(Status.PENDING_EMAIL);
        status = Status.PENDING_KYC;
    }

    /** Tên trên ví là tên trên giấy tờ. */
    void kycVerified(String legalName) {
        requireStatus(Status.PENDING_KYC);
        fullName = legalName;
        status = Status.PENDING_PIN;
    }

    void pinCreated() {
        requireStatus(Status.PENDING_PIN);
        status = Status.PENDING_LINK;
    }

    void activate() {
        requireStatus(Status.PENDING_LINK);
        status = Status.ACTIVE;
    }

    boolean loginLocked(Instant now) {
        return loginLockedUntil != null && loginLockedUntil.isAfter(now);
    }

    void loginFailed(Instant now) {
        failedLogins++;
        if (failedLogins >= MAX_FAILED_LOGINS) {
            failedLogins = 0;
            loginLockedUntil = now.plus(LOGIN_LOCK);
        }
    }

    void changePassword(String newHash) {
        passwordHash = newHash;
        loginSucceeded();
    }

    void loginSucceeded() {
        failedLogins = 0;
        loginLockedUntil = null;
    }

    private void requireStatus(Status expected) {
        if (status != expected) {
            throw new IllegalStateException("Tài khoản đang ở trạng thái " + status + ", cần " + expected);
        }
    }

    UserInfo toInfo() {
        return new UserInfo(id, phone, email, fullName, status == Status.ACTIVE, status == Status.PENDING_LINK);
    }

    Long id() {
        return id;
    }

    String phone() {
        return phone;
    }

    String email() {
        return email;
    }

    String passwordHash() {
        return passwordHash;
    }

    String fullName() {
        return fullName;
    }

    Status status() {
        return status;
    }
}
