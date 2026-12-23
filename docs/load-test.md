# Kết quả thử tải

Cách chạy: bật hệ thống kèm `deploy/docker-compose.loadtest.yml`, rồi `node tools/load-test.ts 32 20` (32 luồng, 20 giây). Script chuyển 1.000đ giữa 100 ví ngẫu nhiên qua API thật (có đăng nhập, PIN, hạn mức, sổ cái, sự kiện, mail) và so tổng tiền trước sau.

Đo ngày 23/12/2026 trên một máy 4 nhân, 16 GB RAM. Backend, Oracle Free, hộp thư giả và script bắn tải chạy chung máy này, nên con số thấp hơn khi tách máy.

| Lần đo | Giao dịch/giây | p50 | p95 | p99 | Lỗi | Lệch tiền |
| --- | --- | --- | --- | --- | --- | --- |
| Ban đầu, PIN băm bằng BCrypt | 33 | 925 ms | 1.558 ms | 1.831 ms | 0 | 0đ |
| PIN băm bằng HMAC, lần chạy thứ hai | 152 | 194 ms | 368 ms | 461 ms | 0 | 0đ |
| Như trên, có gửi log sang LogHub | 120 | 251 ms | 439 ms | 539 ms | 0 | 0đ |
| Như trên, tắt LogHub 6 giây giữa chừng | 132 | 223 ms | 413 ms | 524 ms | 0 | 0đ |

Lần có gửi log thì LogHub và MongoDB cũng chạy trên cùng máy. Các lần đo chênh nhau vài chục phần trăm tùy máy đã "nóng" chưa, nên chỉ nên đọc là khoảng 120 đến 150 giao dịch mỗi giây.

Bản thiết kế đặt mục tiêu 200 giao dịch/giây, máy này **chưa đạt**.

## Điểm nghẽn đã sửa

Xem luồng đang chạy bằng `jstack` thì gần như mọi CPU của backend nằm ở BCrypt khi kiểm tra PIN. PIN chỉ có một triệu khả năng nên băm chậm không cứu được nếu lộ database. PIN được đổi sang HMAC-SHA256 với khóa để ngoài database (`PAYHUB_DATA_KEY`), cộng giới hạn 5 lần sai. PIN cũ tự đổi ở lần nhập đúng kế tiếp. Mật khẩu đăng nhập vẫn dùng BCrypt.

Sau khi sửa, CPU của máy bị dùng hết 100% cho backend, Oracle, chuyển tiếp mạng của Docker, hộp thư giả và script cùng lúc. Tăng pool từ 20 lên 40 kết nối không nhanh hơn (123 giao dịch/giây), nên giữ 20. Muốn nhanh hơn thì tách Oracle sang máy khác hoặc thêm CPU.
