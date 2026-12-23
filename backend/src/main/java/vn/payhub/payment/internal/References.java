package vn.payhub.payment.internal;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.format.DateTimeFormatter;

import org.springframework.stereotype.Component;

import vn.payhub.shared.VietnamTime;

/** Mã giao dịch và mã QR: bỏ I, O, 0, 1 để đọc qua điện thoại không nhầm. */
@Component
class References {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyMMdd").withZone(VietnamTime.ZONE);
    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    private final SecureRandom random = new SecureRandom();
    private final Clock clock;

    References(Clock clock) {
        this.clock = clock;
    }

    String newTransaction() {
        return "PH" + DATE.format(clock.instant()) + randomText(10);
    }

    String newQrCode() {
        return "QR" + randomText(10);
    }

    private String randomText(int length) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < length; i++) {
            text.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        }
        return text.toString();
    }
}
