package vn.payhub.notification;

import java.text.NumberFormat;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

import vn.payhub.identity.UserDirectory;
import vn.payhub.payment.TransactionSucceeded;
import vn.payhub.shared.EmailSender;
import vn.payhub.shared.Money;

/**
 * Chạy bất đồng bộ sau khi giao dịch commit. Mail lỗi thì sự kiện còn nằm trong EVENT_PUBLICATION và được gửi lại
 * khi backend khởi động. Tách hai listener để gửi lại cho người này không làm người kia nhận hai lần.
 */
@Component
class BalanceChangeEmails {

    private static final Locale VIETNAMESE = Locale.forLanguageTag("vi-VN");
    private static final DateTimeFormatter TIME =
            DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy").withZone(ZoneId.of("Asia/Ho_Chi_Minh"));

    private final UserDirectory users;
    private final EmailSender emailSender;

    BalanceChangeEmails(UserDirectory users, EmailSender emailSender) {
        this.users = users;
        this.emailSender = emailSender;
    }

    @ApplicationModuleListener
    void notifySender(TransactionSucceeded event) {
        send(event.senderId(), "-" + format(event.amount().plus(event.fee())),
                "Chuyển tiền đến " + event.receiverName(), event);
    }

    @ApplicationModuleListener
    void notifyReceiver(TransactionSucceeded event) {
        send(event.receiverId(), "+" + format(event.amount()), "Nhận tiền từ " + event.senderName(), event);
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

    private static String format(Money money) {
        return NumberFormat.getIntegerInstance(VIETNAMESE).format(money.value()) + "đ";
    }
}
