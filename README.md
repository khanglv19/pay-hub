# PayHub

Ví điện tử mini viết bằng Java Spring Boot, Oracle và Next.js. Phần lõi là sổ cái ghi sổ kép như ngân hàng. Tiền trong hệ thống là tiền giả lập.

![Màn hình ví, chuyển tiền và biên nhận](docs/man-hinh.png)

**Đã có:**

- Giai đoạn 1: mở ví, xác minh email, eKYC giả lập, mã PIN, chuyển tiền bằng số điện thoại, hạn mức tháng, lịch sử, mail báo biến động số dư.
- Giai đoạn 2: liên kết ngân hàng, nạp, rút, webhook có chữ ký, hỏi lại khi ngân hàng không trả lời, đối soát sao kê mỗi ngày, quên mật khẩu. Ngân hàng là một ứng dụng giả lập riêng, có thể cố ý gây lỗi.

**Chưa có:** QR, hoàn tiền, trang quản trị (giai đoạn 3).

## Chạy thử

Cần Docker Desktop. Mở PowerShell ở thư mục này:

```powershell
powershell -ExecutionPolicy Bypass -File deploy/create-env.ps1
docker compose -f deploy/docker-compose.yml --env-file deploy/.env up -d --build
```

Đã chạy bản cũ thì sau khi `git pull` cũng chạy lại đủ hai lệnh trên: lệnh đầu chỉ thêm khóa còn thiếu, không đổi khóa cũ và không mất dữ liệu.

Lần đầu phải tải image Oracle khoảng 1,3 GB nên sẽ lâu.

| Địa chỉ | Là gì |
| --- | --- |
| http://localhost:3100 | Ví |
| http://localhost:8025 | Hộp thư giả, xem mã xác minh và tin nhắn ngân hàng ở đây |
| http://localhost:8090 | Ngân hàng giả lập: mở tài khoản, chỉnh lỗi, xem sao kê |
| http://localhost:8080/swagger-ui.html | Tài liệu API |

Ba ví mẫu, mỗi ví có 5.000.000đ và đã liên kết một tài khoản ngân hàng có 50.000.000đ. Mật khẩu `Demo@12345`, mã PIN `246810`:

| Số điện thoại | Tên |
| --- | --- |
| 0901000001 | Nguyễn Văn An |
| 0901000002 | Trần Thị Bình |
| 0901000003 | Lê Minh Chi |

Khi mở ví mới, số giấy tờ là 12 chữ số bất kỳ (**đừng dùng số thật**). Số kết thúc bằng `000` sẽ bị từ chối để thử trường hợp eKYC không khớp.

Cổng 3100 đang bận thì thêm dòng `PAYHUB_WEB_PORT=3200` (hoặc cổng khác) vào `deploy/.env` rồi chạy lại lệnh trên.

Tắt: `docker compose -f deploy/docker-compose.yml --env-file deploy/.env down`. Thêm `-v` nếu muốn xóa luôn dữ liệu.

## Thử ngân hàng gặp lỗi

Mở http://localhost:8090, đặt tỷ lệ mất webhook, không trả lời hoặc gửi trùng rồi nạp tiền: giao dịch ở trạng thái "Đang xử lý" và tự về đúng kết quả sau vài giây đến vài phút. Muốn thử hàng loạt (cần Node 22.18 trở lên):

```powershell
node --env-file=deploy/.env tools/bank-chaos.ts
```

Script bật lỗi ngẫu nhiên, gửi 30 lệnh nạp và rút, rồi so từng giao dịch với ngân hàng và tính lại từng số dư.

## Cách tiền được giữ đúng

- Mỗi giao dịch là một bút toán, tổng Nợ luôn bằng tổng Có. Tạo bút toán lệch sẽ báo lỗi ngay trong code.
- Trước khi trừ tiền, hai ví bị khóa bằng `SELECT ... FOR UPDATE` theo id tăng dần, nên không âm số dư và không deadlock.
- Giao dịch, bút toán, hạn mức và khóa chống trùng nằm trong một transaction Oracle.
- `Idempotency-Key` là khóa chính trong bảng, gửi lại bao nhiêu lần cũng chỉ trừ tiền một lần.
- Backend dùng user Oracle không có quyền `UPDATE` hay `DELETE` trên bảng bút toán.

- Nạp chỉ cộng tiền khi ngân hàng báo đã trừ. Rút thì giữ tiền vào tài khoản chờ trước, thất bại thì trả lại cả phí.
- Mất kết nối với ngân hàng không bị coi là thất bại: PayHub hỏi lại bằng mã giao dịch cũ, chỉ gửi lại khi ngân hàng chắc chắn chưa nhận.
- Webhook, hỏi lại và đối soát cùng chốt lệnh ở một chỗ có khóa dòng, nên đến bao nhiêu lần cũng chỉ tính một lần.

Các điều này được kiểm tra trong `TransferTest`, `BankTransferTest` và `LedgerPermissionsTest`, chạy trên Oracle thật.

## Cấu trúc

```
backend/         Spring Boot, chia module: identity, ledger, bankgateway, payment, reconciliation, notification, demo, shared
bank-simulator/  Ngân hàng giả lập, ứng dụng Spring Boot riêng, chỉ nói chuyện với PayHub qua HTTP
web/             Next.js, giữ token trong cookie httpOnly và gọi backend từ phía máy chủ
tools/           Script thử ngân hàng lỗi ngẫu nhiên
deploy/          docker-compose và script tạo user Oracle
```

## Lập trình

```powershell
cd backend; mvn test       # cần Docker, test tự bật Oracle riêng
cd web; npm install; npm run dev
```

Mở repo bằng Claude Code thì các skill trong `.claude/skills` được nạp sẵn.
