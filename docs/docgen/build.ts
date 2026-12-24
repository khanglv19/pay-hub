import { writeFileSync } from "node:fs";

import {
  AlignmentType, BorderStyle, Document, Footer, Header, Packer, PageNumber, Paragraph, TableOfContents, TextRun,
} from "docx";

import { BRAND, bullets, code, FONT, h1, h2, images, note, numbering, p, pageBreak, steps, table, type Block } from "./lib.ts";

const centered = (text: string, size: number, options: { bold?: boolean; color?: string; before?: number; after?: number } = {}) =>
  new Paragraph({
    alignment: AlignmentType.CENTER,
    spacing: { before: options.before ?? 0, after: options.after ?? 80 },
    children: [new TextRun({ text, font: FONT, size, bold: options.bold, color: options.color })],
  });

const cover: (Block | TableOfContents)[] = [
  centered("Tài liệu dự án", 28, { bold: true, color: "55707A", before: 2800 }),
  centered("PayHub", 76, { bold: true, color: BRAND, before: 240 }),
  centered("Ví điện tử mini với sổ cái ghi sổ kép", 34, { before: 120, after: 500 }),
  centered("Java 25, Spring Boot 4, Oracle Database, Next.js 16", 22, { color: "55707A", after: 2600 }),
  centered("Tác giả: Khang", 22),
  centered("Ngày: 24/12/2026", 22),
  centered("Mã nguồn: https://github.com/khanglv19/pay-hub", 22),
  pageBreak(),
  new Paragraph({ children: [new TextRun({ text: "Mục lục", font: FONT, size: 32, bold: true, color: BRAND })], spacing: { after: 200 } }),
  new TableOfContents("Mục lục", { hyperlink: true, headingStyleRange: "1-2" }),
  p("Nếu mục lục còn trống: trong Word bấm chuột phải vào mục lục, chọn Update Field, rồi Update entire table."),
];

const content: Block[] = [
  // ------------------------------------------------------------------ 1
  h1("1. Giới thiệu"),
  h2("1.1. PayHub là gì"),
  p("PayHub là ví điện tử chạy trên web. Khách mở ví, liên kết tài khoản ngân hàng, nạp, rút, chuyển tiền bằng số điện thoại và trả tiền cho cửa hàng bằng mã QR. Nhân viên có trang riêng để tra cứu, xử lý khiếu nại, đối soát và điều chỉnh."),
  p("Phần khó và đáng xem nhất nằm bên trong: **sổ cái ghi sổ kép như ngân hàng**. Mọi đồng tiền đều có nơi đi và nơi đến, nên tiền không tự sinh ra hay biến mất, kể cả khi mạng lỗi, ngân hàng gửi trùng hay hàng chục giao dịch cùng rút từ một ví."),
  ...note("Tiền, ngân hàng và bước nhận diện khuôn mặt đều là giả lập. Khi thử, đừng nhập giấy tờ hay thông tin thật."),
  h2("1.2. Ai dùng"),
  ...table(["Nhóm", "Làm được gì"], [
    ["Khách", "Mở ví, eKYC, liên kết ngân hàng, nạp, rút, chuyển, quét QR, xem biên nhận, báo sự cố"],
    ["Cửa hàng", "Là một ví có mở thêm cửa hàng: tạo mã QR cố định và mã QR theo đơn, xem doanh thu hôm nay, hoàn tiền"],
    ["Hỗ trợ", "Tra cứu giao dịch và khách, trả lời khiếu nại, tạm khóa ví, lập phiếu điều chỉnh"],
    ["Kế toán", "Như hỗ trợ, thêm chạy đối soát, xử lý sai lệch, duyệt phiếu do người khác lập"],
    ["Quản trị", "Đổi biểu phí, thêm và khóa nhân viên, xem nhật ký. Không lập hay duyệt được phiếu tiền"],
  ], [1, 4]),
  h2("1.3. Thuật ngữ"),
  ...table(["Từ", "Nghĩa"], [
    ["Sổ kép", "Mỗi giao dịch ghi ít nhất hai dòng, một bên Nợ, một bên Có, tổng hai bên bằng nhau"],
    ["Bút toán", "Một lần ghi sổ, gồm các dòng Nợ và Có. Ghi rồi không sửa, không xóa"],
    ["Tài khoản đảm bảo thanh toán", "Tài khoản của PayHub ở ngân hàng, giữ tiền thật của khách. Không được ít hơn tổng số dư các ví"],
    ["Đối soát", "So sổ của PayHub với sao kê ngân hàng để tìm chỗ lệch"],
    ["Idempotency", "Gửi cùng một yêu cầu nhiều lần thì kết quả vẫn như gửi một lần"],
    ["Webhook", "Ngân hàng chủ động gọi sang PayHub để báo kết quả"],
    ["eKYC", "Xác minh danh tính qua mạng"],
    ["Xác thực thêm", "Mã OTP và khuôn mặt, chỉ hỏi khi giao dịch có rủi ro"],
  ], [1, 3]),

  // ------------------------------------------------------------------ 2
  h1("2. Công nghệ"),
  ...table(["Công nghệ", "Dùng để làm gì", "Vì sao chọn"], [
    ["Java 25, Spring Boot 4.2", "Backend", "Phổ biến nhất trong ngân hàng và ví điện tử, quản lý transaction chín muồi"],
    ["Spring Modulith 2.2", "Chia module và phát sự kiện", "Có test chặn module gọi sai ranh giới, lưu sự kiện vào Oracle để không mất"],
    ["Oracle Database (bản Free)", "Lưu dữ liệu", "Khóa dòng chắc chắn, phân quyền chi tiết theo bảng, dùng nhiều trong tài chính"],
    ["Flyway", "Tạo và nâng cấp bảng", "Mỗi thay đổi là một file SQL có thứ tự, máy nào chạy cũng ra kết quả giống nhau"],
    ["Next.js 16, React 19, TypeScript", "Web cho khách và nhân viên", "Gọi backend từ phía máy chủ nên trình duyệt không phải giữ token"],
    ["Testcontainers", "Test với Oracle thật", "Khóa dòng và quyền chỉ kiểm tra được trên Oracle thật"],
    ["Playwright", "Test trên trình duyệt", "Đi hết luồng như người dùng"],
    ["Docker Compose", "Chạy cả hệ thống", "Một lệnh là có đủ mọi thành phần"],
    ["LogHub", "Xem log tập trung", "Dự án trước trong cùng bộ, không bắt buộc"],
  ], [1.4, 1.3, 2.6]),

  // ------------------------------------------------------------------ 3
  h1("3. Kiến trúc"),
  h2("3.1. Các thành phần"),
  ...images(["diagram-architecture"], "Hình 1. Các thành phần của PayHub"),
  p("Ngân hàng giả lập là **một ứng dụng riêng**, có database riêng và chỉ nói chuyện với PayHub qua HTTP, đúng như một bên thứ ba thật. Nhờ vậy có thể tắt nó, làm nó chậm hoặc cho nó gửi trùng để xem PayHub phản ứng ra sao."),
  h2("3.2. Vì sao là Modular Monolith"),
  p("Backend là một ứng dụng nhưng chia module có ranh giới rõ. Chuyển tiền phải sửa hai ví, ghi bút toán, tính hạn mức và lưu giao dịch; tất cả cùng thành công hoặc cùng hủy. Trong một ứng dụng và một database, đó chỉ là một transaction Oracle. Nếu tách microservice thì phải tự viết cơ chế bù trừ giữa các dịch vụ, khó hơn nhiều mà quy mô này chưa cần."),
  ...table(["Module", "Trách nhiệm"], [
    ["identity", "Tài khoản, đăng nhập, eKYC, PIN, OTP, xác thực thêm, thiết bị tin cậy"],
    ["ledger", "Sổ cái và số dư. **Nơi duy nhất được đổi số dư**"],
    ["payment", "Chuyển, nạp, rút, QR, hoàn tiền, phí, hạn mức"],
    ["bankgateway", "Liên kết tài khoản, gửi lệnh, nhận webhook, hỏi lại kết quả"],
    ["reconciliation", "Đối soát sao kê, kiểm tra sổ, chốt số dư cuối ngày"],
    ["backoffice", "Nhân viên, khiếu nại, phiếu điều chỉnh, nhật ký thao tác"],
    ["notification", "Mail báo biến động số dư, chỉ nghe sự kiện"],
    ["observability", "Log mỗi request, gửi log sang LogHub"],
    ["shared", "Kiểu tiền, lỗi, bảo mật, tiện ích chung"],
  ], [1, 3]),
  p("Mỗi module chỉ cho bên ngoài thấy các kiểu ở gói gốc, phần còn lại nằm trong gói `internal`. `ModularityTest` đọc toàn bộ code và báo lỗi nếu có module chạm vào phần `internal` của module khác."),
  h2("3.3. Khi nào gọi thẳng, khi nào dùng sự kiện"),
  ...bullets([
    "**Gọi thẳng** khi hai việc phải cùng thành công: `payment` gọi `ledger` để ghi sổ.",
    "**Sự kiện cùng transaction** khi module dưới cần báo ngược lên trên: ngân hàng báo kết quả thì `payment` chốt tiền ngay trong transaction đó.",
    "**Sự kiện sau commit** cho việc phụ như gửi mail. Sự kiện được lưu trong Oracle cùng giao dịch, mail lỗi thì gửi lại khi khởi động.",
  ]),

  // ------------------------------------------------------------------ 4
  h1("4. Sổ cái"),
  h2("4.1. Các loại tài khoản"),
  ...table(["Tài khoản", "Ý nghĩa"], [
    ["Ví của từng khách", "Tiền PayHub đang nợ khách"],
    ["Đảm bảo thanh toán", "Tiền thật nằm ở ngân hàng"],
    ["Tiền chờ rút", "Tiền đã trừ khỏi ví, đang chờ ngân hàng chuyển đi"],
    ["Doanh thu phí", "Phí PayHub đã thu"],
  ], [1, 2]),
  ...note("Luôn đúng: **Đảm bảo thanh toán = tổng các ví + Tiền chờ rút + Doanh thu phí**. Trang tổng quan của nhân viên hiển thị phép tính này, kết quả phải bằng 0đ."),
  h2("4.2. Ví dụ bút toán"),
  ...table(["Việc xảy ra", "Nợ", "Có"], [
    ["An nạp 500.000đ", "Đảm bảo thanh toán 500.000", "Ví An 500.000"],
    ["An chuyển Bình 200.000đ", "Ví An 200.000", "Ví Bình 200.000"],
    ["An trả cửa hàng 100.000đ, phí 1%", "Ví An 100.000", "Ví cửa hàng 99.000\nDoanh thu phí 1.000"],
    ["Cửa hàng hoàn lại", "Ví cửa hàng 99.000\nDoanh thu phí 1.000", "Ví An 100.000"],
    ["An rút 50.000đ, phí 3.000đ", "Ví An 53.000", "Tiền chờ rút 53.000"],
    ["Ngân hàng báo thành công", "Tiền chờ rút 53.000", "Đảm bảo thanh toán 50.000\nDoanh thu phí 3.000"],
    ["Hoặc ngân hàng báo thất bại", "Tiền chờ rút 53.000", "Ví An 53.000"],
  ], [1.6, 1.5, 1.6]),
  h2("4.3. Các luật được giữ bằng cách nào"),
  ...table(["Luật", "Cách giữ"], [
    ["Tổng Nợ bằng tổng Có", "Lớp `JournalRequest` không cho tạo bút toán lệch"],
    ["Bút toán không sửa, không xóa", "User Oracle của ứng dụng không có quyền `UPDATE`, `DELETE` trên bảng bút toán"],
    ["Số dư không âm", "Khóa dòng ví rồi mới kiểm tra, và Oracle có ràng buộc `CHECK`"],
    ["Hai người chuyển chéo nhau không bị kẹt", "Luôn khóa ví theo id tăng dần"],
    ["Bấm hai lần chỉ trừ một lần", "`Idempotency-Key` là khóa chính trong bảng"],
    ["Số dư khớp các dòng sổ", "Kiểm tra lại toàn bộ mỗi lần đối soát"],
    ["Tiền là số nguyên đồng", "Kiểu `Money` bọc `BigDecimal`, không dùng số thực"],
  ], [1.3, 2.5]),

  // ------------------------------------------------------------------ 5
  h1("5. Các luồng chính"),
  h2("5.1. Chuyển tiền"),
  ...images(["diagram-transfer"], "Hình 2. Một lần chuyển tiền"),
  p("PIN được kiểm tra ở transaction riêng. Nếu nằm chung, khi giao dịch bị hủy thì số lần nhập sai cũng bị hủy theo, và kẻ dò PIN sẽ được thử mãi."),
  h2("5.2. Nạp và rút"),
  ...images(["diagram-withdrawal"], "Hình 3. Vòng đời một lần rút tiền"),
  ...bullets([
    "Nạp thì ngược lại: ngân hàng trừ tiền xong ví mới được cộng.",
    "PayHub không gọi ngân hàng khi đang mở transaction Oracle, để ngân hàng chậm không giữ khóa của ví.",
    "**Mất kết nối không phải là thất bại.** Có thể ngân hàng đã trừ tiền rồi mới đứt mạng. PayHub hỏi lại bằng đúng mã giao dịch cũ, và chỉ gửi lại khi ngân hàng chắc chắn chưa nhận.",
    "Webhook, hỏi lại và đối soát đều đi qua một chỗ chốt có khóa dòng, nên kết quả đến bao nhiêu lần cũng chỉ tính một lần.",
  ]),
  h2("5.3. Trả tiền bằng QR"),
  ...table(["Loại mã", "Đặc điểm"], [
    ["Mã cố định", "Dán ở quầy, khách tự nhập số tiền, dùng mãi"],
    ["Mã theo đơn", "Có sẵn số tiền, hết hạn sau 15 phút, chỉ trả được một lần"],
  ], [1, 3]),
  p("Mã theo đơn bị khóa dòng khi trả. Nhiều người cùng quét thì đúng một người trả được, những người còn lại nhận thông báo mã đã được thanh toán. Hoàn tiền tạo một giao dịch mới ngược chiều, trả lại cả phí cho cửa hàng và hạn mức cho khách; giao dịch cũ không bị sửa."),
  h2("5.4. Hạn mức và xác thực thêm"),
  p("Mỗi khách chuyển và trả tối đa 100 triệu đồng mỗi tháng. Ngoài PIN, PayHub hỏi thêm OTP và khuôn mặt khi:"),
  ...bullets([
    "Chuyển hoặc rút trên 10 triệu trong một lần.",
    "Tổng chuyển và rút trong ngày trên 20 triệu, tính lại từ đầu sau mỗi lần xác thực.",
    "Từ 2 triệu trên một thiết bị chưa từng xác thực.",
    "Đã có 10 giao dịch trong 5 phút.",
    "Tổng trả bằng QR trong ngày trên 100 triệu.",
  ]),
  p("Hai mức đầu và mức QR dựa trên quy định cho giao dịch trực tuyến; mức thiết bị mới và mức 10 giao dịch là PayHub tự đặt. Một lần xác thực gắn với đúng loại giao dịch, người nhận và số tiền, dùng một lần, nên không lấy được để duyệt giao dịch khác."),
  h2("5.5. Đối soát"),
  ...steps([
    "1 giờ sáng, PayHub tải sao kê ngày hôm trước của ngân hàng.",
    "So từng dòng với giao dịch của mình. Giao dịch còn treo mà sao kê có kết quả thì chốt luôn.",
    "Chỗ lệch được ghi thành một trong bốn loại: chỉ ngân hàng có, chỉ PayHub có, lệch số tiền, sao kê ghi hai lần.",
    "Tính lại mọi bút toán và số dư, chốt số dư cuối ngày.",
    "Kế toán xử lý chỗ lệch: ghi cách giải quyết hoặc lập phiếu điều chỉnh.",
  ]),
  h2("5.6. Điều chỉnh cần hai người"),
  p("Một người lập phiếu, **một kế toán khác** duyệt thì tiền mới di chuyển. Người lập không tự duyệt được: ứng dụng chặn, và nếu code có sai thì ràng buộc trong Oracle vẫn chặn. Mọi thao tác nằm trong nhật ký mà ứng dụng chỉ có quyền ghi thêm."),

  // ------------------------------------------------------------------ 6
  h1("6. Cơ sở dữ liệu"),
  ...images(["diagram-database"], "Hình 4. Các bảng theo module"),
  p("Có hai user Oracle. `payhub_owner` sở hữu bảng và chạy Flyway. `payhub_app` chạy ứng dụng, chỉ được cấp đúng quyền cần dùng trên từng bảng. Nếu ứng dụng bị chiếm quyền, kẻ tấn công cũng không sửa được bút toán hay xóa nhật ký."),
  ...table(["Bảng đáng chú ý", "Điểm cần biết"], [
    ["lg_entries", "Mỗi dòng Nợ hoặc Có, kèm số dư ví sau khi ghi. Chỉ thêm"],
    ["pm_idempotency_keys", "Khóa chính là người dùng và khóa chống trùng. Cùng khóa mà khác nội dung thì bị từ chối"],
    ["pm_limit_usages", "Hạn mức đã dùng theo tháng"],
    ["bk_requests", "Lệnh gửi ngân hàng, số lần thử và lần thử kế tiếp"],
    ["id_kyc_profiles", "Số giấy tờ được mã hóa AES-256; kèm mã băm có khóa để phát hiện trùng"],
    ["bo_adjustments", "Có ràng buộc người duyệt khác người lập"],
    ["bo_audit_logs", "Nhật ký nhân viên. Chỉ thêm"],
  ], [1.2, 3]),

  // ------------------------------------------------------------------ 7
  h1("7. API"),
  p("Tài liệu đầy đủ, thử được ngay trên trình duyệt: http://localhost:8080/swagger-ui.html. Mọi đường dẫn bắt đầu bằng `/api/v1`."),
  ...table(["Nhóm", "Đường dẫn chính"], [
    ["Tài khoản", "`POST /auth/register`, `/auth/verify-email`, `/auth/login`, `/auth/refresh`, `/auth/logout`, `/auth/password/reset`\n`GET /me`, `POST /kyc`, `POST /pin`, `POST /pin/reset`"],
    ["Ngân hàng", "`GET /banks`, `GET /linked-account`, `POST /linked-accounts`, `POST /linked-accounts/{id}/confirm`"],
    ["Giao dịch", "`GET /wallet`, `/limits`, `/fees`, `/recipients`, `/transactions`\n`POST /transfers`, `/topups`, `/withdrawals`"],
    ["Cửa hàng", "`GET POST /merchant`, `POST /merchant/qr-codes`, `GET /qr-codes/{code}`, `POST /qr-payments`, `POST /merchant/refunds`"],
    ["Xác thực thêm", "`POST /step-ups`, `POST /step-ups/{id}/verify`"],
    ["Khiếu nại", "`GET POST /disputes`"],
    ["Ngân hàng gọi vào", "`POST /webhooks/bank`"],
    ["Nhân viên", "`/admin/auth/login`, `/admin/overview`, `/admin/transactions`, `/admin/customers`, `/admin/disputes`, `/admin/adjustments`, `/admin/reconciliations`, `/admin/mismatches`, `/admin/fees`, `/admin/staff`, `/admin/audit-logs`"],
  ], [1, 4]),
  h2("7.1. Ví dụ chuyển tiền"),
  ...code(`POST /api/v1/transfers
Authorization: Bearer <access token>
Idempotency-Key: 6f1d2c0e-7b57-4c0e-9d0f-2f3c1a8b9e10
X-Device-Id: <mã trình duyệt>

{ "receiverPhone": "0901000002", "amount": 200000, "note": "Tiền cơm", "pin": "246810" }`),
  p("Lỗi luôn cùng một dạng, có mã để chương trình xử lý và câu tiếng Việt để hiện cho người dùng:"),
  ...code(`HTTP/1.1 403
Content-Type: application/problem+json

{ "status": 403, "code": "STEP_UP_REQUIRED",
  "detail": "Giao dịch này cần xác thực thêm bằng mã OTP và khuôn mặt." }`),

  // ------------------------------------------------------------------ 8
  h1("8. Giao diện"),
  h2("8.1. Ví và cửa hàng"),
  ...images(["home", "step-up", "receipt"], "Hình 5. Trang ví, xác thực thêm và biên nhận"),
  ...images(["shop", "qr", "pay"], "Hình 6. Cửa hàng, mã QR theo đơn và màn hình trả tiền của khách"),
  h2("8.2. Trang vận hành"),
  ...images(["admin-overview"], "Hình 7. Tổng quan: việc cần làm và kiểm tra tiền thật có đủ trả khách"),
  ...images(["admin-transaction"], "Hình 8. Chi tiết giao dịch kèm bút toán"),
  ...images(["admin-adjustments"], "Hình 9. Phiếu điều chỉnh"),
  ...images(["admin-audit"], "Hình 10. Nhật ký thao tác"),
  h2("8.3. Cách web giữ phiên đăng nhập"),
  ...bullets([
    "Trình duyệt chỉ giữ cookie `httpOnly`, JavaScript trên trang không đọc được token.",
    "Trang và nút bấm chạy ở máy chủ Next.js, từ đó mới gọi backend.",
    "Access token sống 15 phút. `proxy.ts` tự đổi token mới bằng refresh token, và refresh token cũng thay sau mỗi lần dùng.",
    "Phiên của nhân viên dùng cookie riêng, chỉ gửi cho đường dẫn `/admin`, hết hạn sau 8 giờ.",
  ]),

  // ------------------------------------------------------------------ 9
  h1("9. Cài đặt và chạy"),
  h2("9.1. Chạy cả hệ thống"),
  p("Cần Docker Desktop và Git. Mở PowerShell:"),
  ...code(`git clone https://github.com/khanglv19/pay-hub.git
cd pay-hub
powershell -ExecutionPolicy Bypass -File deploy/create-env.ps1
docker compose -f deploy/docker-compose.yml --env-file deploy/.env up -d --build`),
  p("Lệnh thứ ba tạo mật khẩu và khóa ngẫu nhiên trong `deploy/.env`. File này không được đưa lên GitHub. Lần đầu phải tải Oracle khoảng 1,3 GB. Khi cập nhật bản mới: `git pull`, rồi chạy lại hai lệnh cuối."),
  ...table(["Địa chỉ", "Là gì"], [
    ["http://localhost:3100", "Ví"],
    ["http://localhost:3100/admin", "Trang vận hành"],
    ["http://localhost:8025", "Hộp thư giả: mã xác minh, mã OTP, mail biến động số dư"],
    ["http://localhost:8090", "Ngân hàng giả lập"],
    ["http://localhost:8080/swagger-ui.html", "Tài liệu API"],
  ], [1.4, 2]),
  h2("9.2. Tài khoản mẫu"),
  p("Mọi tài khoản dùng mật khẩu `Demo@12345`, ba ví dùng PIN `246810` và có sẵn 5.000.000đ."),
  ...table(["Đăng nhập", "Là ai"], [
    ["0901000001, 0901000002, 0901000003", "Nguyễn Văn An, Trần Thị Bình, Lê Minh Chi"],
    ["hotro", "Nhân viên hỗ trợ"],
    ["ketoan1, ketoan2", "Hai kế toán"],
    ["admin", "Quản trị"],
  ], [1.4, 2]),
  h2("9.3. Lỗi thường gặp"),
  ...table(["Hiện tượng", "Cách xử lý"], [
    ["Báo cổng 3100 đã có người dùng", "Thêm dòng `PAYHUB_WEB_PORT=3200` vào `deploy/.env` rồi chạy lại"],
    ["Báo thiếu khóa trong deploy/.env", "Chạy lại `deploy/create-env.ps1`, script chỉ thêm khóa còn thiếu"],
    ["Web báo không tải được dữ liệu ngay sau khi bật", "Backend cần khoảng nửa phút để khởi động, tải lại trang sau đó"],
    ["Không nhận được mã OTP", "Mở hộp thư giả ở cổng 8025, mail không đi ra ngoài"],
    ["Muốn xóa hết và làm lại", "Chạy `docker compose ... down -v`. Mọi ví và giao dịch sẽ mất"],
  ], [1.4, 2.4]),
  h2("9.4. Gửi log sang LogHub"),
  p("Bật LogHub, tạo ứng dụng `payhub` và một API key. Thêm `PAYHUB_LOGHUB_API_KEY=...` vào `deploy/.env` rồi chạy lại lệnh `docker compose ... up -d`. Số điện thoại, số tài khoản và email được che trước khi gửi. LogHub tắt thì ví vẫn chạy, log được giữ tạm rồi gửi sau; nếu tắt quá lâu, phần vượt 10.000 dòng bị bỏ và số dòng đã bỏ được báo lại."),

  // ------------------------------------------------------------------ 10
  h1("10. Hướng dẫn demo"),
  p("Kịch bản khoảng mười phút, đi qua những điểm đáng nói nhất. Nên mở sẵn hai cửa sổ trình duyệt, một cửa sổ ẩn danh."),
  h2("10.1. Chuyển tiền và xác thực thêm"),
  ...steps([
    "Đăng nhập An, chuyển 50.000đ cho 0901000002. Chỉ ra tên người nhận bị che bớt.",
    "Chuyển tiếp 2.000.000đ. Vì là thiết bị mới nên phải có thêm mã. Lấy mã ở hộp thư giả.",
    "Bấm \"Thử với khuôn mặt người khác\" để thấy bị từ chối, rồi quét đúng khuôn mặt.",
    "Chuyển lại 2.000.000đ lần nữa: thiết bị đã tin cậy nên không hỏi nữa.",
  ]),
  h2("10.2. Cửa hàng"),
  ...steps([
    "Ở cửa sổ kia đăng nhập Bình, mở cửa hàng, tạo mã cho đơn 45.000đ và chụp màn hình.",
    "An bấm Quét QR, chọn ảnh vừa chụp, nhập PIN. Màn hình của Bình tự chuyển sang đã trả.",
    "Bình mở giao dịch: thực nhận 44.550đ sau phí 1%. Bấm hoàn tiền và xem An nhận đủ 45.000đ.",
  ]),
  h2("10.3. Ngân hàng gặp sự cố"),
  ...images(["bank"], "Hình 11. Bảng điều khiển của ngân hàng giả lập"),
  ...steps([
    "Mở http://localhost:8090, đặt \"Mất webhook\" 100% rồi lưu.",
    "An nạp 100.000đ. Giao dịch ở trạng thái đang xử lý.",
    "Đợi một lúc: PayHub tự hỏi ngân hàng và chốt đúng, dù không nhận được webhook nào.",
    "Đặt lại 0% khi xong.",
  ]),
  h2("10.4. Khiếu nại và điều chỉnh hai người"),
  ...steps([
    "An mở một giao dịch, bấm \"Báo sự cố\".",
    "Vào /admin bằng `hotro`: trả lời khiếu nại, rồi lập phiếu cộng 10.000đ cho An.",
    "Đăng nhập `ketoan1`: duyệt phiếu, mở giao dịch để xem bút toán.",
    "Lập một phiếu bằng chính `ketoan1` để thấy không có nút duyệt.",
    "Đăng nhập `admin`: xem nhật ký có đủ các bước vừa làm.",
  ]),

  // ------------------------------------------------------------------ 11
  h1("11. Bảo mật"),
  ...table(["Rủi ro", "Cách xử lý"], [
    ["Lộ database", "Mật khẩu băm BCrypt. PIN và OTP băm bằng khóa nằm ngoài database. Số giấy tờ và token ngân hàng mã hóa AES-256-GCM"],
    ["Dò PIN, OTP, mật khẩu", "PIN khóa sau 5 lần sai; OTP có hạn 5 phút và giới hạn số lần sai; đăng nhập bị giới hạn tốc độ"],
    ["Trộm token qua mã độc trên trang", "Token nằm trong cookie `httpOnly`"],
    ["Giả làm ngân hàng", "Webhook có chữ ký HMAC"],
    ["Dò danh bạ khách hàng", "Tên người nhận bị che, số lần tra bị giới hạn"],
    ["Token khách dùng ở trang nhân viên", "Hai loại token tách riêng, mỗi loại chỉ vào được khu của mình"],
    ["Nhân viên lạm quyền", "Chia vai trò, điều chỉnh cần hai người, nhật ký không sửa được, khóa nhân viên có hiệu lực ngay"],
    ["Lộ bí mật trên GitHub", "Mọi khóa đọc từ biến môi trường, `deploy/.env` không được commit"],
  ], [1.2, 3]),
  h2("11.1. Vì sao PIN không dùng BCrypt"),
  p("BCrypt cố tình chậm để kẻ có database khó dò mật khẩu. Nhưng PIN 6 số chỉ có một triệu khả năng, chậm đến mấy cũng dò hết được trong thời gian ngắn, trong khi mỗi lần chuyển tiền phải trả giá bằng rất nhiều CPU. PayHub băm PIN bằng HMAC với khóa để ngoài database: chỉ có database thì không dò được. Mật khẩu vẫn dùng BCrypt vì có rất nhiều khả năng."),

  // ------------------------------------------------------------------ 12
  h1("12. Kiểm thử"),
  ...table(["Loại", "Kiểm tra gì"], [
    ["Test backend trên Oracle thật (57)", "Chuyển tiền đồng thời, khóa chống trùng, hạn mức, QR nhiều người cùng quét, hoàn tiền, xác thực thêm, ngân hàng lỗi, đối soát, quyền trên bảng, vai trò nhân viên, ranh giới module"],
    ["Test ngân hàng giả lập (4)", "Tài khoản, lệnh trùng, sao kê"],
    ["Kịch bản trình duyệt (7)", "Mở ví tới rút tiền, quét ảnh QR và hoàn tiền, xác thực thêm, khiếu nại và điều chỉnh, khóa ví, tách khu nhân viên"],
    ["Thử lỗi ngẫu nhiên", "`tools/bank-chaos.ts` bật lỗi ở ngân hàng, gửi 30 lệnh rồi so từng lệnh và từng số dư"],
    ["Thử tải", "`tools/load-test.ts` chuyển tiền liên tục giữa 100 ví rồi so tổng tiền"],
  ], [1.3, 3]),
  p("GitHub Actions chạy test Java, build web, và bật cả hệ thống bằng Docker để chạy kịch bản trình duyệt cho mỗi pull request."),
  h2("12.1. Kết quả thử tải"),
  ...table(["Lần đo", "Giao dịch/giây", "p95", "Lỗi", "Lệch tiền"], [
    ["PIN băm bằng BCrypt", "33", "1.558 ms", "0", "0đ"],
    ["PIN băm bằng HMAC", "152", "368 ms", "0", "0đ"],
    ["Có gửi log sang LogHub", "120", "439 ms", "0", "0đ"],
  ], [2, 1.2, 1, 0.7, 1]),
  p("Đo trên máy 4 nhân, 16 GB RAM, chạy chung backend, Oracle, hộp thư và cả script bắn tải. Mục tiêu 200 giao dịch mỗi giây **chưa đạt** trên máy này, vì CPU đã dùng hết. Chi tiết ở `docs/load-test.md`."),

  // ------------------------------------------------------------------ 13
  h1("13. Hạn chế và hướng phát triển"),
  ...bullets([
    "Ngân hàng, eKYC và khuôn mặt là giả lập. Làm thật cần giấy phép và hợp đồng với ngân hàng.",
    "Giới hạn tốc độ nằm trong bộ nhớ của một backend. Chạy nhiều bản cùng lúc thì cần chỗ đếm chung.",
    "Người bán chưa được miễn hạn mức tháng khi tự chuyển tiền cho người khác. Tiền nhận, hoàn và rút không tính vào hạn mức.",
    "Hoàn tiền chỉ hoàn đủ, chưa hoàn một phần.",
    "Chưa liên kết với ví điện tử khác.",
    "Chưa có hệ thống phát hiện gian lận riêng, chỉ có các ngưỡng cố định.",
  ]),

  // ------------------------------------------------------------------ 14
  h1("14. Trạng thái và cách làm tiếp"),
  p("Dự án **tạm dừng từ 24/12/2026**. Cả bốn giai đoạn đã xong và nằm trên nhánh `main`. Lý do dừng: hệ thống chạy được nhưng còn khó dùng."),
  h2("14.1. Việc nên làm đầu tiên"),
  p("Trước tiên cần chốt chỗ nào khó dùng nhất. Các điểm dưới đây là phỏng đoán, chưa phải quyết định:"),
  ...bullets([
    "Hiện mã OTP ngay trên màn hình ở chế độ demo, thay vì phải mở hộp thư giả.",
    "Thêm một trang bắt đầu gom ví, trang nhân viên, hộp thư và ngân hàng, kèm nút đăng nhập nhanh bằng tài khoản mẫu.",
    "Rút ngắn các bước mở ví mới.",
    "Gom các lệnh bật và tắt vào một file bấm đúp.",
  ]),
  h2("14.2. Bản đồ mã nguồn"),
  ...table(["Muốn sửa", "Xem ở"], [
    ["Từng module backend", "`backend/src/main/java/vn/payhub/<tên module>`"],
    ["Dữ liệu mẫu", "`backend/src/main/java/vn/payhub/demo`"],
    ["Bảng Oracle", "`backend/src/main/resources/db/migration`, thêm file mới chứ không sửa file cũ"],
    ["Giao diện", "`web/src`"],
    ["Ngân hàng giả lập", "`bank-simulator`"],
    ["Chạy bằng Docker", "`deploy`"],
    ["Tài liệu này", "`docs/docgen/build.ts`"],
  ], [1, 2.4]),
  h2("14.3. Các bước làm tiếp"),
  ...steps([
    "Đọc `docs/PROGRESS.md` để biết việc còn mở, rồi `CLAUDE.md` để biết quy ước và chỗ dễ vướng.",
    "Chạy `git pull`, bật hệ thống theo chương 9 và chạy lại test.",
    "Tạo nhánh mới, sửa, mở pull request, đợi CI đạt rồi merge.",
    "Cập nhật `docs/PROGRESS.md` và tài liệu này.",
  ]),

  // ------------------------------------------------------------------ phụ lục
  h1("Phụ lục A. Biến cấu hình"),
  ...table(["Biến trong deploy/.env", "Ý nghĩa"], [
    ["ORACLE_PASSWORD, PAYHUB_OWNER_PASSWORD, PAYHUB_APP_PASSWORD", "Mật khẩu quản trị Oracle và hai user của PayHub"],
    ["PAYHUB_JWT_SECRET", "Khóa ký token đăng nhập"],
    ["PAYHUB_DATA_KEY", "Khóa mã hóa dữ liệu và băm PIN. **Đổi khóa này là mất dữ liệu đã mã hóa và mọi PIN**"],
    ["PAYHUB_BANK_API_KEY, PAYHUB_BANK_WEBHOOK_SECRET", "Khóa gọi ngân hàng và khóa ký webhook"],
    ["PAYHUB_WEB_PORT", "Cổng của web, mặc định 3100"],
    ["PAYHUB_PROFILE", "Mặc định `demo`. Đặt `prod` để không tạo dữ liệu mẫu"],
    ["PAYHUB_ADMIN_PASSWORD", "Mật khẩu tài khoản admin đầu tiên khi không dùng dữ liệu mẫu"],
    ["PAYHUB_LOGHUB_URL, PAYHUB_LOGHUB_API_KEY", "Nơi nhận log. Không có khóa thì không gửi"],
  ], [2, 2.4]),
  h1("Phụ lục B. Câu hỏi hay gặp khi phỏng vấn"),
  ...[
    ["Hai người cùng rút tiền từ một ví thì sao?", "Mỗi giao dịch khóa dòng ví bằng SELECT FOR UPDATE trước khi đọc số dư. Người đến sau phải chờ và đọc số dư mới, nên không thể cùng tiêu một khoản tiền."],
    ["Vì sao khóa ví theo id tăng dần?", "Nếu An chuyển Bình và Bình chuyển An cùng lúc, mỗi bên khóa ví của mình trước thì hai bên chờ nhau mãi. Khóa cùng một thứ tự thì một bên luôn đi trước."],
    ["Khách bấm hai lần hoặc mạng gửi lại thì sao?", "Mỗi yêu cầu có Idempotency-Key, được ghi làm khóa chính trong cùng transaction với giao dịch. Yêu cầu thứ hai thấy khóa đã có và nhận lại kết quả cũ."],
    ["Ngân hàng không trả lời thì trả tiền lại cho khách à?", "Không. Không trả lời nghĩa là chưa biết. Nếu trả lại mà ngân hàng đã chuyển thì mất tiền. PayHub giữ tiền ở tài khoản chờ và hỏi lại đến khi rõ, quá 24 giờ thì chuyển cho người."],
    ["Vì sao không dùng microservice?", "Các bước chuyển tiền phải cùng thành công hoặc cùng hủy, một transaction là cách đơn giản và chắc nhất. Ranh giới module đã rõ và được test, nên sau này có lý do thật thì vẫn tách được."],
    ["Làm sao biết số dư đúng?", "Số dư lưu sẵn để đọc nhanh, nhưng luôn tính lại được từ các dòng sổ. Đối soát so hai con số đó mỗi ngày, và so với sao kê ngân hàng."],
    ["Vì sao test bằng Oracle thật thay vì H2?", "Phần dễ sai nhất là khóa dòng, quyền và cú pháp riêng của Oracle. H2 không giống ở đúng những chỗ đó nên test xanh cũng không nói lên điều gì."],
    ["Khó nhất là gì?", "Nhiều nguồn cùng báo kết quả một lần rút: webhook gửi trùng, bước hỏi lại và đối soát. Cách giải là đưa tất cả về một chỗ chốt, khóa dòng lệnh rồi kiểm tra lại trạng thái trước khi đổi tiền."],
  ].flatMap(([question, answer]) => [
    new Paragraph({ keepNext: true, spacing: { before: 160, after: 60 }, children: [new TextRun({ text: question, bold: true, font: FONT, color: BRAND })] }),
    p(answer),
  ]),
];

const heading = (size: number, color: string) => ({ font: FONT, size, bold: true, color });
const document = new Document({
  creator: "Khang",
  title: "PayHub: tài liệu dự án",
  features: { updateFields: true },
  styles: {
    default: {
      document: { run: { font: FONT, size: 22 } },
      heading1: {
        run: heading(34, BRAND),
        paragraph: { spacing: { before: 120, after: 200 }, keepNext: true, border: { bottom: { style: BorderStyle.SINGLE, size: 8, color: BRAND, space: 6 } } },
      },
      heading2: { run: heading(26, "12303A"), paragraph: { spacing: { before: 280, after: 120 }, keepNext: true } },
    },
  },
  numbering: { config: numbering() },
  sections: [
    {
      properties: {
        page: { size: { width: 11906, height: 16838 }, margin: { top: 1440, bottom: 1440, left: 1440, right: 1440 } },
        titlePage: true,
      },
      headers: {
        default: new Header({ children: [new Paragraph({ alignment: AlignmentType.RIGHT, children: [new TextRun({ text: "PayHub: tài liệu dự án", font: FONT, size: 18, color: "55707A" })] })] }),
      },
      footers: {
        default: new Footer({
          children: [new Paragraph({ alignment: AlignmentType.CENTER, children: [new TextRun({ children: ["Trang ", PageNumber.CURRENT, " / ", PageNumber.TOTAL_PAGES], font: FONT, size: 18, color: "55707A" })] })],
        }),
      },
      children: [...cover, ...content],
    },
  ],
});

writeFileSync(`${import.meta.dirname}/../PayHub-tai-lieu-du-an.docx`, await Packer.toBuffer(document));
