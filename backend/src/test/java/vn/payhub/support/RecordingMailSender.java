package vn.payhub.support;

import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSenderImpl;

/** Giữ mail trong bộ nhớ thay vì gửi đi. */
public class RecordingMailSender extends JavaMailSenderImpl {

    private static final Pattern CODE = Pattern.compile("\\b\\d{6}\\b");

    private final List<SimpleMailMessage> messages = new CopyOnWriteArrayList<>();
    private final Set<String> failing = ConcurrentHashMap.newKeySet();

    @Override
    public void send(SimpleMailMessage... toSend) {
        for (SimpleMailMessage message : toSend) {
            if (failing.contains(message.getTo()[0])) {
                throw new MailSendException("Giả lập máy chủ mail lỗi");
            }
            messages.add(message);
        }
    }

    public void failFor(String address) {
        failing.add(address);
    }

    public List<SimpleMailMessage> sentTo(String address) {
        return messages.stream().filter(message -> message.getTo()[0].equals(address)).toList();
    }

    public String lastCodeFor(String address) {
        Matcher matcher = CODE.matcher(sentTo(address).getLast().getText());
        if (!matcher.find()) {
            throw new AssertionError("Mail không có mã OTP");
        }
        return matcher.group();
    }
}
