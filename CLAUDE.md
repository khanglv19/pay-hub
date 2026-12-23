# PayHub: ghi chú cho người (và Claude) phát triển tiếp

Bản thiết kế đã duyệt: https://claude.ai/artifact/64iBPt9TU9kzcHEWX3KzX4
Trao đổi với chủ dự án (Khang) bằng tiếng Việt đơn giản.

## Quy ước

- Repo để công khai: không commit bí mật. Mật khẩu và khóa chỉ đọc từ biến môi trường.
- Backend là Modular Monolith (Spring Modulith). Kiểu công khai của module nằm ở gói gốc của module, phần nội bộ nằm trong `internal`. Module khác chỉ gọi qua gói gốc hoặc nghe sự kiện.
- Chỉ module `ledger` được đổi số dư. Bút toán đã ghi thì không sửa, không xóa; sai thì ghi bút toán đảo.
- Tiền là số nguyên đồng, dùng kiểu `Money` (bọc `BigDecimal`), không dùng `double`.
- Khóa ví bằng `SELECT ... FOR UPDATE` theo id tăng dần, khóa xong mới kiểm tra số dư và hạn mức.
- Hai user Oracle: `payhub_owner` chạy Flyway, `payhub_app` chạy backend. Bảng mới phải tự `GRANT` quyền vừa đủ cho `${app_user}`.
- Lỗi trả về dạng ProblemDetail, có `code` và thông báo tiếng Việt.
- Test dùng Oracle thật qua Testcontainers, không dùng H2.
