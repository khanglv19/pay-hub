# PayHub

Ví điện tử mini viết bằng Java Spring Boot, Oracle và Next.js. Phần lõi là sổ cái ghi sổ kép như ngân hàng. Tiền trong hệ thống là tiền giả lập.

![Màn hình ví, chuyển tiền và biên nhận](docs/man-hinh.png)

> Dự án tạm dừng từ 24/12/2026, bốn giai đoạn đã xong. Trạng thái và cách làm tiếp: [docs/PROGRESS.md](docs/PROGRESS.md). Tài liệu đầy đủ: [docs/PayHub-tai-lieu-du-an.docx](docs/PayHub-tai-lieu-du-an.docx).

**Đã có:**

- Giai đoạn 1: mở ví, xác minh email, eKYC giả lập, mã PIN, chuyển tiền bằng số điện thoại, hạn mức tháng, lịch sử, mail báo biến động số dư.
- Giai đoạn 2: liên kết ngân hàng, nạp, rút, webhook có chữ ký, hỏi lại khi ngân hàng không trả lời, đối soát sao kê mỗi ngày, quên mật khẩu. Ngân hàng là một ứng dụng giả lập riêng, có thể cố ý gây lỗi.
- Giai đoạn 3: cửa hàng nhận tiền bằng QR tĩnh và QR động, phí người bán, hoàn tiền, xác thực thêm bằng OTP và khuôn mặt giả lập cho giao dịch rủi ro, khiếu nại, và trang vận hành cho nhân viên.
- Giai đoạn 4: gửi log sang [LogHub](https://github.com/khanglv19/log-hub), thử tải, CI, tài liệu.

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
| http://localhost:3100/admin | Trang vận hành cho nhân viên |
| http://localhost:8025 | Hộp thư giả, xem mã xác minh và tin nhắn ngân hàng ở đây |
| http://localhost:8090 | Ngân hàng giả lập: mở tài khoản, chỉnh lỗi, xem sao kê |
| http://localhost:8080/swagger-ui.html | Tài liệu API |

Ba ví mẫu, mỗi ví có 5.000.000đ và đã liên kết một tài khoản ngân hàng có 50.000.000đ. Mật khẩu `Demo@12345`, mã PIN `246810`:

| Số điện thoại | Tên |
| --- | --- |
| 0901000001 | Nguyễn Văn An |
| 0901000002 | Trần Thị Bình |
| 0901000003 | Lê Minh Chi |

Bốn nhân viên mẫu cho trang vận hành, cùng mật khẩu `Demo@12345`:

| Tên đăng nhập | Vai trò | Làm được gì |
| --- | --- | --- |
| hotro | Hỗ trợ | Tra cứu, trả lời khiếu nại, khóa ví, lập phiếu điều chỉnh |
| ketoan1, ketoan2 | Kế toán | Thêm đối soát và duyệt phiếu do người khác lập |
| admin | Quản trị | Biểu phí, nhân viên, nhật ký. Không duyệt được tiền |

Chạy không có dữ liệu demo (`PAYHUB_PROFILE=prod`) thì đặt `PAYHUB_ADMIN_PASSWORD` trong `deploy/.env` để có tài khoản `admin` đầu tiên.

Khi mở ví mới, số giấy tờ là 12 chữ số bất kỳ (**đừng dùng số thật**). Số kết thúc bằng `000` sẽ bị từ chối để thử trường hợp eKYC không khớp.

Cổng 3100 đang bận thì thêm dòng `PAYHUB_WEB_PORT=3200` (hoặc cổng khác) vào `deploy/.env` rồi chạy lại lệnh trên.

Tắt: `docker compose -f deploy/docker-compose.yml --env-file deploy/.env down`. Thêm `-v` nếu muốn xóa luôn dữ liệu.

## Thử QR và xác thực thêm

1. Đăng nhập Bình, bấm "Cửa hàng", tạo mã cho một đơn rồi chụp màn hình mã QR.
2. Mở cửa sổ ẩn danh, đăng nhập An, bấm "Quét QR" rồi chọn ảnh vừa chụp (hoặc gõ mã ghi dưới hình). Trả xong thì màn hình của Bình tự đổi.
3. Bình mở giao dịch đó để hoàn tiền.
4. An chuyển 2.000.000đ: vì là thiết bị mới nên phải nhập mã trong hộp thư và quét khuôn mặt giả lập.

## Thử ngân hàng gặp lỗi

Mở http://localhost:8090, đặt tỷ lệ mất webhook, không trả lời hoặc gửi trùng rồi nạp tiền: giao dịch ở trạng thái "Đang xử lý" và tự về đúng kết quả sau vài giây đến vài phút. Muốn thử hàng loạt (cần Node 22.18 trở lên):

```powershell
node --env-file=deploy/.env tools/bank-chaos.ts
```

Script bật lỗi ngẫu nhiên, gửi 30 lệnh nạp và rút, rồi so từng giao dịch với ngân hàng và tính lại từng số dư.

## Gửi log sang LogHub

PayHub ghi mỗi request một dòng log, kèm mã theo dõi `X-Trace-Id`. Muốn xem trên LogHub: bật LogHub, tạo ứng dụng `payhub` và một API key ở đó, thêm dòng `PAYHUB_LOGHUB_API_KEY=...` vào `deploy/.env` rồi chạy lại lệnh `docker compose ... up -d`. Số điện thoại, số tài khoản và email được che trước khi gửi. LogHub tắt thì ví vẫn chạy bình thường.

## Thử tải

Trên máy 4 nhân chạy chung mọi thứ: khoảng 120 đến 150 lần chuyển mỗi giây, không lỗi, không lệch đồng nào. Cách chạy và số đo ở [docs/load-test.md](docs/load-test.md).

## Tài liệu

Tài liệu đầy đủ (kiến trúc, sổ cái, API, cơ sở dữ liệu, kịch bản demo, câu hỏi phỏng vấn): [docs/PayHub-tai-lieu-du-an.docx](docs/PayHub-tai-lieu-du-an.docx).

## Cách tiền được giữ đúng

- Mỗi giao dịch là một bút toán, tổng Nợ luôn bằng tổng Có. Tạo bút toán lệch sẽ báo lỗi ngay trong code.
- Trước khi trừ tiền, hai ví bị khóa bằng `SELECT ... FOR UPDATE` theo id tăng dần, nên không âm số dư và không deadlock.
- Giao dịch, bút toán, hạn mức và khóa chống trùng nằm trong một transaction Oracle.
- `Idempotency-Key` là khóa chính trong bảng, gửi lại bao nhiêu lần cũng chỉ trừ tiền một lần.
- Backend dùng user Oracle không có quyền `UPDATE` hay `DELETE` trên bảng bút toán.

- Nạp chỉ cộng tiền khi ngân hàng báo đã trừ. Rút thì giữ tiền vào tài khoản chờ trước, thất bại thì trả lại cả phí.
- Mất kết nối với ngân hàng không bị coi là thất bại: PayHub hỏi lại bằng mã giao dịch cũ, chỉ gửi lại khi ngân hàng chắc chắn chưa nhận.
- Webhook, hỏi lại và đối soát cùng chốt lệnh ở một chỗ có khóa dòng, nên đến bao nhiêu lần cũng chỉ tính một lần.

- Mã QR động bị khóa dòng khi trả, nên nhiều người cùng quét thì chỉ một người trả được.
- Điều chỉnh số dư cần hai người: người lập không tự duyệt được, Oracle cũng có ràng buộc chặn. Mọi thao tác của nhân viên nằm trong nhật ký chỉ ghi thêm.

Các điều này được kiểm tra trong `TransferTest`, `BankTransferTest`, `MerchantTest`, `BackofficeTest` và `LedgerPermissionsTest`, chạy trên Oracle thật.

## Cấu trúc

```
backend/         Spring Boot, chia module: identity, ledger, bankgateway, payment, reconciliation, backoffice, notification, observability, demo, shared
bank-simulator/  Ngân hàng giả lập, ứng dụng Spring Boot riêng, chỉ nói chuyện với PayHub qua HTTP
web/             Next.js, giữ token trong cookie httpOnly và gọi backend từ phía máy chủ
tools/           Script thử ngân hàng lỗi ngẫu nhiên và thử tải
deploy/          docker-compose và script tạo user Oracle
```

## Lập trình

```powershell
cd backend; mvn test       # cần Docker, test tự bật Oracle riêng
cd web; npm install; npm run dev
cd web; npx playwright install chromium; npm run e2e   # kịch bản trên trình duyệt, cần cả hệ thống đang chạy
```

Mở repo bằng Claude Code thì các skill trong `.claude/skills` được nạp sẵn.
