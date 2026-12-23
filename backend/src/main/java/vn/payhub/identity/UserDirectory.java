package vn.payhub.identity;

import java.util.Optional;

public interface UserDirectory {

    UserInfo get(long userId);

    /** @param phone số đã chuẩn hóa */
    Optional<UserInfo> findActiveByPhone(String phone);
}
