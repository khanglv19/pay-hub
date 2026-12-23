# PayHub

Ví điện tử mini viết bằng Java Spring Boot, Oracle và Next.js. Phần lõi là sổ cái ghi sổ kép như ngân hàng. Tiền trong hệ thống là tiền giả lập.

![Màn hình ví, chuyển tiền và biên nhận](docs/man-hinh.png)

**Đã có (giai đoạn 1):** mở ví, xác minh email, eKYC giả lập, mã PIN, chuyển tiền bằng số điện thoại, hạn mức tháng, lịch sử, mail báo biến động số dư.

**Chưa có:** liên kết ngân hàng, nạp và rút (giai đoạn 2); QR, phí, hoàn tiền, trang quản trị (giai đoạn 3).

## Chạy thử

Cần Docker Desktop. Mở PowerShell ở thư mục này:

```powershell
powershell -ExecutionPolicy Bypass -File deploy/create-env.ps1
docker compose -f deploy/docker-compose.yml --env-file deploy/.env up -d --build
```

Lần đầu phải tải image Oracle khoảng 1,3 GB nên sẽ lâu.

| Địa chỉ | Là gì |
| --- | --- |
| http://localhost:3100 | Ví |
| http://localhost:8025 | Hộp thư giả, xem mã xác minh ở đây |
| http://localhost:8080/swagger-ui.html | Tài liệu API |

Ba ví mẫu, mỗi ví có 5.000.000đ. Mật khẩu `Demo@12345`, mã PIN `246810`:

| Số điện thoại | Tên |
| --- | --- |
| 0901000001 | Nguyễn Văn An |
| 0901000002 | Trần Thị Bình |
| 0901000003 | Lê Minh Chi |

Khi mở ví mới, số giấy tờ là 12 chữ số bất kỳ (**đừng dùng số thật**). Số kết thúc bằng `000` sẽ bị từ chối để thử trường hợp eKYC không khớp.

Cổng 3100 đang bận thì thêm dòng `PAYHUB_WEB_PORT=3200` (hoặc cổng khác) vào `deploy/.env` rồi chạy lại lệnh trên.

Tắt: `docker compose -f deploy/docker-compose.yml --env-file deploy/.env down`. Thêm `-v` nếu muốn xóa luôn dữ liệu.

## Cách tiền được giữ đúng

- Mỗi giao dịch là một bút toán, tổng Nợ luôn bằng tổng Có. Tạo bút toán lệch sẽ báo lỗi ngay trong code.
- Trước khi trừ tiền, hai ví bị khóa bằng `SELECT ... FOR UPDATE` theo id tăng dần, nên không âm số dư và không deadlock.
- Giao dịch, bút toán, hạn mức và khóa chống trùng nằm trong một transaction Oracle.
- `Idempotency-Key` là khóa chính trong bảng, gửi lại bao nhiêu lần cũng chỉ trừ tiền một lần.
- Backend dùng user Oracle không có quyền `UPDATE` hay `DELETE` trên bảng bút toán.

Các điều này được kiểm tra trong `TransferTest` và `LedgerPermissionsTest`, chạy trên Oracle thật.

## Cấu trúc

```
backend/   Spring Boot, chia module: identity, ledger, payment, notification, demo, shared
web/       Next.js, giữ token trong cookie httpOnly và gọi backend từ phía máy chủ
deploy/    docker-compose và script tạo user Oracle
```

## Lập trình

```powershell
cd backend; mvn test       # cần Docker, test tự bật Oracle riêng
cd web; npm install; npm run dev
```

Mở repo bằng Claude Code thì các skill trong `.claude/skills` được nạp sẵn.
