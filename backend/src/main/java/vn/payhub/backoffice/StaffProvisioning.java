package vn.payhub.backoffice;

/** Tạo nhân viên khi khởi động: tài khoản quản trị đầu tiên, dữ liệu demo và test. */
public interface StaffProvisioning {

    /** Bỏ qua nếu tên đăng nhập đã có. */
    void createIfMissing(String username, String fullName, String password, StaffRole role);
}
