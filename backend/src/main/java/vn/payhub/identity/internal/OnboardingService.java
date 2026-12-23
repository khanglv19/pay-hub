package vn.payhub.identity.internal;

import java.time.Clock;
import java.time.LocalDate;
import java.time.Period;
import java.time.ZoneId;
import java.util.Locale;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vn.payhub.identity.UserActivated;
import vn.payhub.shared.ApiException;

/** eKYC giả lập và tạo PIN lần đầu. */
@Service
class OnboardingService {

    private static final ZoneId VIETNAM = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final int MIN_AGE = 15;
    /** Đuôi số giấy tờ khiến bước đối chiếu giả lập trả về "không khớp", để demo được trường hợp bị từ chối. */
    private static final String REJECTED_SUFFIX = "000";

    private final UserRepository users;
    private final KycProfileRepository profiles;
    private final PinRepository pins;
    private final DataCrypto crypto;
    private final PasswordEncoder passwords;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    OnboardingService(UserRepository users, KycProfileRepository profiles, PinRepository pins, DataCrypto crypto,
            PasswordEncoder passwords, ApplicationEventPublisher events, Clock clock) {
        this.users = users;
        this.profiles = profiles;
        this.pins = pins;
        this.crypto = crypto;
        this.passwords = passwords;
        this.events = events;
        this.clock = clock;
    }

    @Transactional
    public void submitKyc(long userId, String fullName, LocalDate dateOfBirth, String idNumber) {
        User user = inStatus(userId, User.Status.PENDING_KYC);
        if (Period.between(dateOfBirth, LocalDate.now(clock.withZone(VIETNAM))).getYears() < MIN_AGE) {
            throw ApiException.unprocessable("KYC_TOO_YOUNG", "Bạn phải từ đủ 15 tuổi để mở ví.");
        }
        if (idNumber.endsWith(REJECTED_SUFFIX)) {
            throw ApiException.unprocessable("KYC_REJECTED", "Thông tin không khớp với giấy tờ, vui lòng kiểm tra lại.");
        }
        String numberHash = crypto.hmac("id-number:" + idNumber);
        if (profiles.existsByIdNumberHash(numberHash)) {
            throw idNumberUsed();
        }
        String legalName = fullName.trim().replaceAll("\\s+", " ").toUpperCase(Locale.forLanguageTag("vi"));
        try {
            profiles.saveAndFlush(new KycProfile(userId, legalName, dateOfBirth, crypto.encrypt(idNumber), numberHash,
                    clock.instant()));
        } catch (DataIntegrityViolationException e) {
            throw idNumberUsed();
        }
        user.kycVerified(legalName);
    }

    @Transactional
    public void createPin(long userId, String pin) {
        User user = inStatus(userId, User.Status.PENDING_PIN);
        PinRules.requireStrong(pin);
        activate(user, pin);
    }

    /** Bên nghe UserActivated chạy cùng transaction, nên tài khoản hoạt động và ví luôn xuất hiện cùng nhau. */
    @Transactional
    void activate(User user, String pin) {
        pins.save(new Pin(user.id(), passwords.encode(pin), clock.instant()));
        user.activate();
        users.flush();
        events.publishEvent(new UserActivated(user.id()));
    }

    private User inStatus(long userId, User.Status expected) {
        return users.lockById(userId).filter(user -> user.status() == expected)
                .orElseThrow(() -> ApiException.conflict("WRONG_STEP", "Bước này không còn phù hợp với tài khoản của bạn."));
    }

    private static ApiException idNumberUsed() {
        return ApiException.conflict("ID_NUMBER_USED", "Số giấy tờ này đã được dùng cho một ví khác.");
    }
}
