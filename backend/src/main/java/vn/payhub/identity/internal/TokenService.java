package vn.payhub.identity.internal;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;

import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import vn.payhub.shared.ApiException;
import vn.payhub.shared.DataCrypto;
import vn.payhub.shared.PayHubProperties;

@Service
class TokenService {

    record Tokens(String accessToken, long expiresInSeconds, String refreshToken) {
    }

    private final JwtEncoder encoder;
    private final RefreshTokenRepository refreshTokens;
    private final UserRepository users;
    private final PayHubProperties properties;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    TokenService(JwtEncoder encoder, RefreshTokenRepository refreshTokens, UserRepository users,
            PayHubProperties properties, Clock clock) {
        this.encoder = encoder;
        this.refreshTokens = refreshTokens;
        this.users = users;
        this.properties = properties;
        this.clock = clock;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    Tokens startSession(User user) {
        return issue(user.id(), UUID.randomUUID().toString());
    }

    /** Khóa dòng user trước rồi mới đọc token, để việc thu hồi cả họ không bỏ sót token vừa được cấp. */
    @Transactional(noRollbackFor = ApiException.class)
    Tokens refresh(String refreshToken) {
        String hash = DataCrypto.sha256(refreshToken);
        User user = refreshTokens.findUserIdByTokenHash(hash).flatMap(users::lockById)
                .orElseThrow(TokenService::sessionExpired);
        RefreshToken token = refreshTokens.findByTokenHash(hash).orElseThrow(TokenService::sessionExpired);
        Instant now = clock.instant();
        if (!token.valid(now) || user.status() == User.Status.LOCKED) {
            throw sessionExpired();
        }
        if (token.reused(now)) {
            refreshTokens.revokeFamily(token.familyId(), now);
            throw sessionExpired();
        }
        token.rotate(now);
        return issue(token.userId(), token.familyId());
    }

    @Transactional
    void endSession(String refreshToken) {
        String hash = DataCrypto.sha256(refreshToken);
        refreshTokens.findUserIdByTokenHash(hash).flatMap(users::lockById)
                .flatMap(user -> refreshTokens.findByTokenHash(hash))
                .ifPresent(token -> refreshTokens.revokeFamily(token.familyId(), clock.instant()));
    }

    /** Đổi mật khẩu thì mọi thiết bị phải đăng nhập lại. Bên gọi đang khóa dòng user. */
    @Transactional(propagation = Propagation.MANDATORY)
    void endAllSessions(long userId) {
        refreshTokens.revokeAll(userId, clock.instant());
    }

    private Tokens issue(long userId, String familyId) {
        Instant now = clock.instant();
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String refreshToken = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        refreshTokens.save(new RefreshToken(userId, familyId, DataCrypto.sha256(refreshToken),
                now.plus(properties.refreshTokenTtl())));

        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("payhub")
                .subject(Long.toString(userId))
                .issuedAt(now)
                .expiresAt(now.plus(properties.accessTokenTtl()))
                .build();
        String accessToken = encoder.encode(
                JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
        return new Tokens(accessToken, properties.accessTokenTtl().toSeconds(), refreshToken);
    }

    private static ApiException sessionExpired() {
        return ApiException.unauthorized("SESSION_EXPIRED", "Phiên đăng nhập đã hết hạn, vui lòng đăng nhập lại.");
    }
}
