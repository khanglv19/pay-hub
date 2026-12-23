package vn.payhub.identity.internal;

import java.time.Clock;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import org.springframework.data.domain.Limit;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vn.payhub.identity.UserDirectory;
import vn.payhub.identity.UserInfo;
import vn.payhub.identity.UserProvisioning;
import vn.payhub.shared.ApiException;

@Service
class UserService implements UserDirectory, UserProvisioning {

    private final UserRepository users;
    private final OnboardingService onboarding;
    private final PasswordEncoder passwords;
    private final Clock clock;

    UserService(UserRepository users, OnboardingService onboarding, PasswordEncoder passwords, Clock clock) {
        this.users = users;
        this.onboarding = onboarding;
        this.passwords = passwords;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public User find(long userId) {
        return users.findById(userId)
                .orElseThrow(() -> ApiException.unauthorized("UNAUTHENTICATED", "Vui lòng đăng nhập lại."));
    }

    @Override
    @Transactional(readOnly = true)
    public UserInfo get(long userId) {
        return find(userId).toInfo();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<UserInfo> findActiveByPhone(String phone) {
        return users.findByPhone(phone).map(User::toInfo).filter(UserInfo::active);
    }

    @Override
    @Transactional(readOnly = true)
    public List<UserInfo> search(String text, int limit) {
        String pattern = "%" + text.strip().toUpperCase(Locale.ROOT).replaceAll("[%_!]", "!$0") + "%";
        return users.search(pattern, Limit.of(limit)).stream().map(User::toInfo).toList();
    }

    @Override
    @Transactional
    public long createActiveUser(NewUser request) {
        User user = new User(request.phone(), clock.instant());
        user.setCredentials(request.email(), passwords.encode(request.password()), request.fullName());
        user.emailVerified();
        user.kycVerified(request.fullName());
        users.save(user);
        users.flush();
        onboarding.savePin(user, request.pin());
        onboarding.bankLinked(user.id());
        return user.id();
    }
}
