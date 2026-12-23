package vn.payhub.identity;

/** Tạo thẳng tài khoản đã kích hoạt, chỉ dùng cho dữ liệu demo và test. */
public interface UserProvisioning {

    long createActiveUser(NewUser user);

    record NewUser(String phone, String email, String fullName, String password, String pin) {
    }
}
