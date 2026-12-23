package vn.payhub.identity.internal;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import vn.payhub.shared.DataCrypto;

/**
 * PIN chỉ có một triệu khả năng nên băm chậm như BCrypt không chống được dò khi lộ database, mà lại tốn khoảng 100 ms CPU
 * cho mỗi giao dịch. PIN vì vậy được băm bằng HMAC với khóa nằm ngoài database, giống cách ngân hàng dùng thiết bị giữ
 * khóa; dò trực tuyến thì bị chặn bởi giới hạn 5 lần sai.
 */
@Component
class PinHasher {

    private static final String PREFIX = "hmac:";

    private final DataCrypto crypto;
    private final PasswordEncoder passwords;

    PinHasher(DataCrypto crypto, PasswordEncoder passwords) {
        this.crypto = crypto;
        this.passwords = passwords;
    }

    /** Có id người dùng bên trong nên hai người trùng PIN vẫn có mã băm khác nhau. */
    String hash(long userId, String pin) {
        return PREFIX + crypto.hmac("pin:" + userId + ":" + pin);
    }

    boolean matches(long userId, String pin, String hash) {
        return isOld(hash) ? passwords.matches(pin, hash) : DataCrypto.sameHash(hash(userId, pin), hash);
    }

    /** PIN tạo trước khi đổi cách băm vẫn là BCrypt, được đổi sang HMAC ở lần nhập đúng kế tiếp. */
    boolean isOld(String hash) {
        return !hash.startsWith(PREFIX);
    }
}
