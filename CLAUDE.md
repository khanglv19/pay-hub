# PayHub: ghi chú cho người (và Claude) phát triển tiếp

Đọc trước: `docs/PROGRESS.md` (trạng thái, việc còn mở; dự án đang tạm dừng), rồi `docs/PayHub-tai-lieu-du-an.docx`.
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
- Web viết bằng TypeScript (`strict`, `allowJs: false`), không thêm file JavaScript. Ngoại lệ duy nhất là `eslint.config.mjs` do Next.js sinh ra.

- `bank-simulator` là ứng dụng riêng, đóng vai bên thứ ba: không dùng chung code hay database với backend.
- Mọi kết quả ngân hàng (webhook, hỏi lại, đối soát) chốt qua `BankOrders.complete`. Lỗi mạng hoặc hết giờ chờ là "chưa rõ", không phải thất bại. Gọi HTTP luôn nằm ngoài transaction Oracle.

## Lệnh

- Cả hệ thống: `docker compose -f deploy/docker-compose.yml --env-file deploy/.env up -d --build` (web :3100, API :8080, hộp thư :8025, ngân hàng :8090)
- Test backend: `cd backend && mvn test` (cần Docker; một test: `mvn test -Dtest=TransferTest`)
- Test ngân hàng: `cd bank-simulator && mvn test`; thử lỗi ngẫu nhiên: `node --env-file=deploy/.env tools/bank-chaos.ts`
- Kịch bản trình duyệt (cần cả hệ thống đang chạy với dữ liệu demo): `cd web && npm run e2e`
- Thử tải: bật thêm `deploy/docker-compose.loadtest.yml` rồi `node tools/load-test.ts 32 20`; kết quả ở `docs/load-test.md`
- Web: `cd web && npm run build && npm run lint` (đọc `web/AGENTS.md`: Next.js 16 khác bản cũ)
- Tạo lại file Word `docs/PayHub-tai-lieu-du-an.docx`: `cd docs/docgen && npm install && npm run build` (chụp lại hình: `npm run shots`, cần hệ thống đang chạy với dữ liệu demo). Sửa tính năng thì sửa luôn `docs/docgen/build.ts`.

## Điểm dễ vướng

- Token khách và token nhân viên khác nhau (claim `staff`): `/api/v1/admin/**` chỉ nhận nhân viên, phần còn lại chỉ nhận khách. Vai trò kiểm tra bằng `StaffService.require` trong từng endpoint, đọc lại từ database mỗi lần.
- PIN băm bằng HMAC với `PAYHUB_DATA_KEY` (`PinHasher`), mật khẩu băm bằng BCrypt. Đổi `PAYHUB_DATA_KEY` là mọi PIN và dữ liệu mã hóa hỏng.
- Log không được có PIN, OTP, mật khẩu. `LogMasker` che số điện thoại, số tài khoản, email, nhưng chỉ ở phần gửi sang LogHub.
- Việc gì của nhân viên cũng phải gọi `AuditLog.record` trong cùng transaction với việc đó.
- Giao dịch trừ tiền của khách phải qua `StepUpPolicy.check` khi đang giữ khóa ví. Một lần xác thực tăng cường gắn với đúng loại, người nhận và số tiền.
- Người bán chưa được miễn hạn mức tháng khi tự chuyển tiền đi; tiền nhận, hoàn và rút thì không tính vào hạn mức.
- Trên web, khóa chống lặp lấy từ `newIdempotencyKey()` ở máy chủ, vì `crypto.randomUUID` của trình duyệt không có khi mở bằng địa chỉ LAN không https.

- Dịch vụ cần lưu lại lần nhập sai (OTP, PIN, mật khẩu) dùng `noRollbackFor = ApiException.class`, nên phải kiểm tra trước rồi mới ghi.
- `BankOrderCompleted` phải nghe đồng bộ (`@EventListener`), không dùng `@ApplicationModuleListener`: tiền và lệnh phải chốt trong cùng transaction.
- `Ledger.lockWallets` từ chối ví bị khóa, còn `Ledger.post` thì không, để tiền đang đi dở vẫn về đúng ví.
- Không đưa mã OTP vào sự kiện: sự kiện được lưu trong bảng `EVENT_PUBLICATION`. Mã gửi qua `EmailSender.sendAfterCommit`.
- `src/proxy.ts` của web đổi access token hết hạn, vì Server Component không ghi được cookie.
