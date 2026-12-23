package vn.payhub.backoffice.internal;

import java.sql.Types;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vn.payhub.backoffice.StaffProvisioning;
import vn.payhub.backoffice.StaffRole;
import vn.payhub.shared.ApiException;
import vn.payhub.shared.RateLimiter;

/** Tài khoản nhân viên, tách hẳn khỏi tài khoản khách. */
@Service
class StaffService implements StaffProvisioning {

    record Staff(long id, String username, String fullName, StaffRole role, String status) {
    }

    record StaffSession(String accessToken, long expiresInSeconds, Staff staff) {
    }

    private record Credentials(long id, String passwordHash, String status) {
    }

    private static final Logger log = LoggerFactory.getLogger(StaffService.class);
    private static final Duration SESSION = Duration.ofHours(8);
    private static final String SELECT = "SELECT id, username, full_name, role, status FROM bo_staff ";

    private final JdbcClient jdbc;
    private final PasswordEncoder passwords;
    private final JwtEncoder tokens;
    private final RateLimiter rateLimiter;
    private final AuditLog audit;
    private final Clock clock;
    private final String firstAdminPassword;
    private final String unknownUserHash;

    StaffService(JdbcClient jdbc, PasswordEncoder passwords, JwtEncoder tokens, RateLimiter rateLimiter, AuditLog audit,
            Clock clock, @Value("${payhub.admin-password:}") String firstAdminPassword) {
        this.jdbc = jdbc;
        this.passwords = passwords;
        this.tokens = tokens;
        this.rateLimiter = rateLimiter;
        this.audit = audit;
        this.clock = clock;
        this.firstAdminPassword = firstAdminPassword;
        this.unknownUserHash = passwords.encode("unknown");
    }

    /** Hệ thống mới chưa có nhân viên nào thì cần một quản trị viên đầu tiên, mật khẩu lấy từ biến môi trường. */
    @EventListener(ApplicationReadyEvent.class)
    void createFirstAdmin() {
        if (!firstAdminPassword.isBlank() && all().isEmpty()) {
            createIfMissing("admin", "Quản trị viên", firstAdminPassword, StaffRole.ADMIN);
            log.info("Đã tạo tài khoản quản trị đầu tiên");
        }
    }

    StaffSession login(String username, String password) {
        rateLimiter.check("staff-login:" + username, 10, Duration.ofMinutes(15));
        Credentials found = jdbc.sql("SELECT id, password_hash, status FROM bo_staff WHERE username = :username")
                .param("username", username).query(Credentials.class).optional().orElse(null);
        // Vẫn băm khi tên không tồn tại, để thời gian trả lời không lộ tên nào có thật.
        boolean matches = passwords.matches(password, found == null ? unknownUserHash : found.passwordHash());
        if (found == null || !matches || !"ACTIVE".equals(found.status())) {
            throw ApiException.unauthorized("BAD_CREDENTIALS", "Tên đăng nhập hoặc mật khẩu không đúng.");
        }
        Staff staff = get(found.id());
        Instant now = clock.instant();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("payhub")
                .subject(Long.toString(staff.id()))
                .claim("staff", true)
                .issuedAt(now)
                .expiresAt(now.plus(SESSION))
                .build();
        String token = tokens.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
        return new StaffSession(token, SESSION.toSeconds(), staff);
    }

    /** Đọc lại vai trò mỗi lần gọi, nên khóa hay đổi quyền một nhân viên có hiệu lực ngay. */
    Staff require(long staffId, StaffRole... allowed) {
        Staff staff = get(staffId);
        if (!"ACTIVE".equals(staff.status())) {
            throw ApiException.unauthorized("UNAUTHENTICATED", "Tài khoản nhân viên đã bị khóa.");
        }
        if (allowed.length > 0 && !List.of(allowed).contains(staff.role())) {
            throw ApiException.forbidden("ROLE_NOT_ALLOWED", "Vai trò của bạn không làm được việc này.");
        }
        return staff;
    }

    private Staff get(long id) {
        return jdbc.sql(SELECT + "WHERE id = :id").param("id", id).query(Staff.class).optional()
                .orElseThrow(() -> ApiException.unauthorized("UNAUTHENTICATED", "Vui lòng đăng nhập lại."));
    }

    List<Staff> all() {
        return jdbc.sql(SELECT + "ORDER BY id").query(Staff.class).list();
    }

    @Transactional
    void create(long adminId, String username, String fullName, String password, StaffRole role) {
        try {
            insert(username, fullName, password, role);
        } catch (DuplicateKeyException e) {
            throw ApiException.conflict("USERNAME_TAKEN", "Tên đăng nhập này đã có.");
        }
        audit.record(adminId, "CREATE_STAFF", username, "Vai trò " + role);
    }

    @Transactional
    void setLocked(long adminId, long staffId, boolean locked) {
        if (adminId == staffId) {
            throw ApiException.conflict("SELF_LOCK", "Bạn không thể tự khóa tài khoản của mình.");
        }
        Staff target = get(staffId);
        jdbc.sql("UPDATE bo_staff SET status = :status WHERE id = :id")
                .param("status", locked ? "LOCKED" : "ACTIVE")
                .param("id", staffId)
                .update();
        audit.record(adminId, locked ? "LOCK_STAFF" : "UNLOCK_STAFF", target.username(), null);
    }

    @Override
    @Transactional
    public void createIfMissing(String username, String fullName, String password, StaffRole role) {
        if (jdbc.sql("SELECT COUNT(*) FROM bo_staff WHERE username = :username").param("username", username)
                .query(Integer.class).single() == 0) {
            insert(username, fullName, password, role);
        }
    }

    private void insert(String username, String fullName, String password, StaffRole role) {
        jdbc.sql("""
                INSERT INTO bo_staff (id, username, full_name, password_hash, role, created_at)
                VALUES (bo_staff_seq.NEXTVAL, :username, :fullName, :hash, :role, :now)""")
                .param("username", username)
                .param("fullName", fullName)
                .param("hash", passwords.encode(password))
                .param("role", role.name())
                .param("now", clock.instant().atOffset(ZoneOffset.UTC), Types.TIMESTAMP_WITH_TIMEZONE)
                .update();
    }
}
