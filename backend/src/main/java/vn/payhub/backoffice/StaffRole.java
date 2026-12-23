package vn.payhub.backoffice;

public enum StaffRole {
    /** Tra cứu, trả lời khiếu nại, khóa ví, đề nghị điều chỉnh. */
    SUPPORT,
    /** Thêm đối soát và duyệt điều chỉnh. */
    ACCOUNTANT,
    /** Quản lý nhân viên, biểu phí, xem nhật ký. Không duyệt tiền. */
    ADMIN
}
