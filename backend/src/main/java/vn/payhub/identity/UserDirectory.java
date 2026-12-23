package vn.payhub.identity;

import java.util.List;
import java.util.Optional;

public interface UserDirectory {

    UserInfo get(long userId);

    /** @param phone số đã chuẩn hóa */
    Optional<UserInfo> findActiveByPhone(String phone);

    /** @param text số điện thoại hoặc một phần họ tên; người mới nhất xếp trước */
    List<UserInfo> search(String text, int limit);
}
