package vn.payhub.observability.internal;

import java.util.regex.Pattern;

/** Che số điện thoại, số tài khoản, số giấy tờ và email trước khi log rời khỏi PayHub. */
final class LogMasker {

    private static final Pattern EMAIL = Pattern.compile("\\b([\\w.+-])[\\w.+-]*@([\\w-]+(?:\\.[\\w-]+)+)");
    private static final Pattern PHONE = Pattern.compile("(?<![\\w])(0\\d{2})\\d{4}(\\d{3})(?!\\w)");
    private static final Pattern LONG_NUMBER = Pattern.compile("(?<![\\w])\\d{5,}(\\d{4})(?!\\w)");

    private LogMasker() {
    }

    static String mask(String text) {
        if (text == null) {
            return null;
        }
        String masked = EMAIL.matcher(text).replaceAll("$1***@$2");
        masked = PHONE.matcher(masked).replaceAll("$1****$2");
        return LONG_NUMBER.matcher(masked).replaceAll("****$1");
    }
}
