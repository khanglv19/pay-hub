package vn.payhub.notification;

import java.time.format.DateTimeFormatter;

import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

import vn.payhub.identity.UserDirectory;
import vn.payhub.payment.TransactionFailed;
import vn.payhub.payment.TransactionSucceeded;
import vn.payhub.payment.TransactionType;
import vn.payhub.shared.EmailSender;
import vn.payhub.shared.VietnamTime;

/**
 * Chạy bất đồng bộ sau khi giao dịch commit. Mail lỗi thì sự kiện còn nằm trong EVENT_PUBLICATION và được gửi lại
 * khi backend khởi động. Tách hai listener để gửi lại cho người này không làm người kia nhận hai lần.
 */
@Component
class BalanceChangeEmails {

    private static final DateTimeFormatter TIME =
            DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy").withZone(VietnamTime.ZONE);

    private final UserDirectory users;
    private final EmailSender emailSender;

    BalanceChangeEmails(UserDirectory users, EmailSender emailSender) {
        this.users = users;
        this.emailSender = emailSender;
    }

    @ApplicationModuleListener
    void notifySender(TransactionSucceeded event) {
        if (event.senderId() == null) {
            return;
        }
        String description = switch (event.type()) {
            case WITHDRAWAL -> "Rút tiền về ";
            case QR_PAYMENT -> "Thanh toán cho ";
            case REFUND -> "Hoàn tiền cho ";
            case ADJUSTMENT -> "Điều chỉnh giảm bởi ";
            case TRANSFER, TOP_UP -> "Chuyển tiền đến ";
        };
        send(event.senderId(), "-" + event.debited().display(), description + event.receiverName(), event);
    }

    @ApplicationModuleListener
    void notifyReceiver(TransactionSucceeded event) {
        if (event.receiverId() == null) {
            return;
        }
        String description = switch (event.type()) {
            case TOP_UP -> "Nạp tiền từ ";
            case QR_PAYMENT -> "Khách thanh toán: ";
            case REFUND -> "Được hoàn tiền từ ";
            case ADJUSTMENT -> "Điều chỉnh tăng bởi ";
            case TRANSFER, WITHDRAWAL -> "Nhận tiền từ ";
        };
        send(event.receiverId(), "+" + event.credited().display(), description + event.senderName(), event);
    }

    @ApplicationModuleListener
    void notifyFailure(TransactionFailed event) {
        boolean withdrawal = event.type() == TransactionType.WITHDRAWAL;
        String what = withdrawal ? "Rút tiền không thành công" : "Nạp tiền không thành công";
        emailSender.send(users.get(event.userId()).email(), "PayHub: " + what, """
                %s: %s
                %s
                Số tiền: %s
                Thời gian: %s
                Mã giao dịch: %s
                """.formatted(what, event.reason(),
                withdrawal ? "Toàn bộ tiền và phí đã được trả lại ví." : "Ví của bạn không thay đổi.",
                event.amount().display(), TIME.format(event.completedAt()), event.reference()));
    }

    private void send(long userId, String change, String description, TransactionSucceeded event) {
        emailSender.send(users.get(userId).email(), "PayHub: " + change, """
                %s
                Số tiền: %s
                Lời nhắn: %s
                Thời gian: %s
                Mã giao dịch: %s
                """.formatted(description, change, event.note() == null ? "(không có)" : event.note(),
                TIME.format(event.completedAt()), event.reference()));
    }
}
