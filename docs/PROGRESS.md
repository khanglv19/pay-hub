# Trạng thái PayHub

**Tạm dừng từ 24/12/2026.** Cả bốn giai đoạn trong bản thiết kế đã xong và nằm trên `main`. Lý do dừng: hệ thống chạy được nhưng còn khó dùng. Nếu làm tiếp, bắt đầu từ mục "Dễ dùng hơn" bên dưới.

## Đọc gì trước

1. File này: đang ở đâu, còn gì mở.
2. [PayHub-tai-lieu-du-an.docx](PayHub-tai-lieu-du-an.docx): toàn bộ dự án, từ nghiệp vụ, kiến trúc, sổ cái, API, cơ sở dữ liệu tới cài đặt, kịch bản demo và câu hỏi phỏng vấn.
3. [CLAUDE.md](../CLAUDE.md): quy ước khi sửa code và những chỗ dễ vướng.
4. [Bản thiết kế ban đầu](https://claude.ai/artifact/64iBPt9TU9kzcHEWX3KzX4) và [kết quả thử tải](load-test.md).

## Đã xong

- Giai đoạn 1 ([PR 1](https://github.com/khanglv19/pay-hub/pull/1)): mở ví, eKYC giả lập, PIN, sổ cái, chuyển tiền, hạn mức, lịch sử.
- Giai đoạn 2 ([PR 2](https://github.com/khanglv19/pay-hub/pull/2)): ngân hàng giả lập, liên kết, nạp, rút, webhook, đối soát, quên mật khẩu.
- Giai đoạn 3 ([PR 3](https://github.com/khanglv19/pay-hub/pull/3)): cửa hàng, QR, hoàn tiền, xác thực thêm, khiếu nại, trang vận hành.
- Giai đoạn 4 ([PR 4](https://github.com/khanglv19/pay-hub/pull/4)): gửi log sang LogHub, thử tải, CI, tài liệu Word.

Lần kiểm tra cuối (23/12/2026): CI của PR 4 đạt cả bốn phần, gồm test backend trên Oracle thật, test ngân hàng, build web, và kịch bản trình duyệt trên cả hệ thống trong Docker.

## Còn mở

### Dễ dùng hơn (làm trước)

Cần hỏi Khang chỗ nào khó dùng nhất trước khi sửa. Những điểm dưới đây là phỏng đoán khi đọc lại hệ thống, chưa được Khang xác nhận:

- Lấy mã OTP phải mở hộp thư giả ở một địa chỉ khác. Ở chế độ demo có thể hiện mã ngay trên màn hình.
- Có bốn địa chỉ khác nhau (ví, trang nhân viên, hộp thư, ngân hàng). Có thể thêm một trang bắt đầu gom lại và nút đăng nhập nhanh bằng tài khoản mẫu.
- Mở ví mới qua nhiều bước: xác minh email, eKYC, tạo PIN, liên kết ngân hàng.
- Muốn chạy phải gõ nhiều lệnh. Có thể gom vào một file bấm đúp để bật và tắt.

### Kỹ thuật

- Thử tải đạt khoảng 120 đến 150 giao dịch mỗi giây, mục tiêu là 200. Nghẽn ở CPU của máy thử.
- Người bán chưa được miễn hạn mức tháng khi tự chuyển tiền đi.
- Giới hạn tốc độ nằm trong bộ nhớ, chạy nhiều bản backend thì cần chỗ đếm chung.
- Hoàn tiền chưa hoàn được một phần.
- Liên kết với ví điện tử khác: đã bàn và hoãn lại.

## Bản đồ mã nguồn

| Muốn sửa | Xem ở |
| --- | --- |
| Ghi sổ và số dư | `backend/src/main/java/vn/payhub/ledger` |
| Chuyển, nạp, rút, QR, phí, hạn mức | `backend/src/main/java/vn/payhub/payment` |
| Đăng nhập, eKYC, PIN, OTP | `backend/src/main/java/vn/payhub/identity` |
| Gọi ngân hàng, webhook | `backend/src/main/java/vn/payhub/bankgateway` |
| Đối soát | `backend/src/main/java/vn/payhub/reconciliation` |
| Nhân viên, điều chỉnh, nhật ký | `backend/src/main/java/vn/payhub/backoffice` |
| Dữ liệu mẫu | `backend/src/main/java/vn/payhub/demo` |
| Bảng Oracle | `backend/src/main/resources/db/migration` (thêm file mới, không sửa file cũ) |
| Giao diện | `web/src` |
| Ngân hàng giả lập | `bank-simulator` |
| Chạy bằng Docker | `deploy` |

## Khi quay lại

1. `git pull` rồi chạy hệ thống theo [README](../README.md).
2. Chạy test để chắc mọi thứ còn đúng (lệnh trong `CLAUDE.md`).
3. Tạo nhánh mới, sửa, mở pull request, đợi CI đạt rồi merge.
4. Cập nhật file này và tài liệu Word (`docs/docgen/build.ts`).
