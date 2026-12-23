package vn.payhub.identity.internal;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vn.payhub.shared.ApiException;
import vn.payhub.shared.PhoneNumber;
import vn.payhub.shared.RateLimiter;

@Service
class AuthService {

    private static final Duration RATE_WINDOW = Duration.ofMinutes(5);

    private final UserRepository users;
    private final OtpService otps;
    private final TokenService tokens;
    private final PasswordEncoder passwords;
    private final RateLimiter rateLimiter;
    private final Clock clock;
    /** So với hash này khi số điện thoại không tồn tại, để thời gian trả lời không lộ số nào đã đăng ký. */
    private final String dummyHash;

    AuthService(UserRepository users, OtpService otps, TokenService tokens, PasswordEncoder passwords,
            RateLimiter rateLimiter, Clock clock) {
        this.users = users;
        this.otps = otps;
        this.tokens = tokens;
        this.passwords = passwords;
        this.rateLimiter = rateLimiter;
        this.clock = clock;
        this.dummyHash = passwords.encode("dummy");
    }

    /** Số hoặc email chưa xác minh thì được đăng ký lại, để gõ nhầm email không làm mất số điện thoại. */
    @Transactional
    public void register(String rawPhone, String rawEmail, String fullName, String password) {
        String phone = PhoneNumber.normalize(rawPhone);
        String email = rawEmail.trim().toLowerCase(Locale.ROOT);
        rateLimiter.check("register:" + phone, 5, RATE_WINDOW);

        User user = users.lockByPhone(phone).orElseGet(() -> new User(phone, clock.instant()));
        if (user.status() != User.Status.PENDING_EMAIL) {
            throw ApiException.conflict("PHONE_TAKEN", "Số điện thoại này đã có tài khoản.");
        }
        users.findByEmail(email).filter(other -> !other.id().equals(user.id())).ifPresent(other -> {
            throw emailTaken();
        });
        user.setCredentials(email, passwords.encode(password), fullName.trim());
        try {
            users.saveAndFlush(user);
        } catch (DataIntegrityViolationException e) {
            throw ApiException.conflict("ACCOUNT_TAKEN", "Số điện thoại hoặc email này vừa được đăng ký.");
        }
        otps.issue(user, Otp.Purpose.VERIFY_EMAIL);
    }

    @Transactional(noRollbackFor = ApiException.class)
    public TokenService.Tokens verifyEmail(String rawPhone, String code) {
        String phone = PhoneNumber.normalize(rawPhone);
        rateLimiter.check("verify-email:" + phone, 10, RATE_WINDOW);
        User user = pendingEmail(phone);
        otps.verify(user, Otp.Purpose.VERIFY_EMAIL, code);
        user.emailVerified();
        return tokens.startSession(user);
    }

    @Transactional
    public void resendOtp(String rawPhone) {
        String phone = PhoneNumber.normalize(rawPhone);
        rateLimiter.check("resend-otp:" + phone, 5, RATE_WINDOW);
        otps.issue(pendingEmail(phone), Otp.Purpose.VERIFY_EMAIL);
    }

    @Transactional(noRollbackFor = ApiException.class)
    public TokenService.Tokens login(String rawPhone, String password) {
        String phone = PhoneNumber.normalize(rawPhone);
        rateLimiter.check("login:" + phone, 20, RATE_WINDOW);
        Instant now = clock.instant();
        User user = users.lockByPhone(phone).orElse(null);
        if (user != null && user.loginLocked(now)) {
            throw ApiException.forbidden("LOGIN_LOCKED",
                    "Bạn nhập sai mật khẩu quá nhiều lần. Vui lòng thử lại sau 15 phút.");
        }
        boolean matches = passwords.matches(password, user == null ? dummyHash : user.passwordHash());
        if (user == null || !matches) {
            if (user != null) {
                user.loginFailed(now);
            }
            throw ApiException.unauthorized("BAD_CREDENTIALS", "Số điện thoại hoặc mật khẩu không đúng.");
        }
        user.loginSucceeded();
        if (user.status() == User.Status.PENDING_EMAIL) {
            throw ApiException.forbidden("EMAIL_NOT_VERIFIED", "Bạn chưa xác minh email.");
        }
        if (user.status() == User.Status.LOCKED) {
            throw ApiException.forbidden("ACCOUNT_LOCKED", "Tài khoản đang bị khóa. Vui lòng liên hệ hỗ trợ.");
        }
        return tokens.startSession(user);
    }

    /** Luôn trả lời như nhau, để không ai dùng chỗ này dò số điện thoại đã đăng ký. */
    @Transactional
    public void requestPasswordReset(String rawPhone) {
        String phone = PhoneNumber.normalize(rawPhone);
        rateLimiter.check("reset-password:" + phone, 3, RATE_WINDOW);
        users.lockByPhone(phone).filter(AuthService::canResetPassword).ifPresent(user -> {
            try {
                otps.issue(user, Otp.Purpose.RESET_PASSWORD);
            } catch (ApiException e) {
                // Mã trước vừa gửi chưa đủ 60 giây: người dùng dùng mã đó.
            }
        });
    }

    @Transactional(noRollbackFor = ApiException.class)
    public void resetPassword(String rawPhone, String code, String newPassword) {
        String phone = PhoneNumber.normalize(rawPhone);
        rateLimiter.check("verify-reset:" + phone, 10, RATE_WINDOW);
        User user = users.lockByPhone(phone).filter(AuthService::canResetPassword)
                .orElseThrow(AuthService::otpExpired);
        otps.verify(user, Otp.Purpose.RESET_PASSWORD, code);
        user.changePassword(passwords.encode(newPassword));
        tokens.endAllSessions(user.id());
    }

    private static boolean canResetPassword(User user) {
        return user.status() != User.Status.PENDING_EMAIL && user.status() != User.Status.LOCKED;
    }

    private User pendingEmail(String phone) {
        return users.lockByPhone(phone)
                .filter(user -> user.status() == User.Status.PENDING_EMAIL)
                .orElseThrow(AuthService::otpExpired);
    }

    private static ApiException otpExpired() {
        return ApiException.unprocessable("OTP_EXPIRED", "Mã đã hết hiệu lực, vui lòng yêu cầu mã mới.");
    }

    private static ApiException emailTaken() {
        return ApiException.conflict("EMAIL_TAKEN", "Email này đã có tài khoản.");
    }
}
