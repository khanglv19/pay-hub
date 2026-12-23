package vn.payhub.identity;

public interface UserActivation {

    /** Báo tài khoản ngân hàng đã liên kết. Người dùng đang chờ bước này sẽ được kích hoạt; ai đã hoạt động thì thôi. */
    void bankLinked(long userId);
}
