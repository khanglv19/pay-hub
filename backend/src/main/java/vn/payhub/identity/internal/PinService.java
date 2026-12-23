package vn.payhub.identity.internal;

import java.time.Clock;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vn.payhub.identity.PinVerifier;
import vn.payhub.shared.ApiException;

@Service
class PinService implements PinVerifier {

    private final UserRepository users;
    private final PinRepository pins;
    private final OtpService otps;
    private final PinHasher hasher;
    private final Clock clock;

    PinService(UserRepository users, PinRepository pins, OtpService otps, PinHasher hasher, Clock clock) {
        this.users = users;
        this.pins = pins;
        this.otps = otps;
        this.hasher = hasher;
        this.clock = clock;
    }

    @Override
    @Transactional(noRollbackFor = ApiException.class)
    public void verify(long userId, String pin) {
        Pin stored = pins.lockByUserId(userId).orElseThrow(PinService::noPin);
        if (stored.locked()) {
            throw pinLocked();
        }
        if (!hasher.matches(userId, pin, stored.hash())) {
            int left = stored.failed();
            if (left == 0) {
                throw pinLocked();
            }
            throw ApiException.unprocessable("PIN_INCORRECT", "Mã PIN không đúng. Bạn còn " + left + " lần thử.");
        }
        stored.succeeded();
        if (hasher.isOld(stored.hash())) {
            stored.change(hasher.hash(userId, pin), clock.instant());
        }
    }

    @Transactional
    public void requestReset(long userId) {
        otps.issue(activeUser(userId), Otp.Purpose.RESET_PIN);
    }

    @Transactional(noRollbackFor = ApiException.class)
    public void reset(long userId, String otp, String newPin) {
        PinRules.requireStrong(newPin);
        User user = activeUser(userId);
        otps.verify(user, Otp.Purpose.RESET_PIN, otp);
        pins.lockByUserId(userId).orElseThrow(PinService::noPin).change(hasher.hash(userId, newPin), clock.instant());
    }

    private User activeUser(long userId) {
        return users.lockById(userId).filter(user -> user.status() == User.Status.ACTIVE)
                .orElseThrow(PinService::noPin);
    }

    private static ApiException noPin() {
        return ApiException.conflict("PIN_NOT_SET", "Bạn chưa tạo mã PIN.");
    }

    private static ApiException pinLocked() {
        return ApiException.forbidden("PIN_LOCKED", "Mã PIN đã bị khóa do nhập sai 5 lần. Vui lòng đặt lại mã PIN.");
    }
}
