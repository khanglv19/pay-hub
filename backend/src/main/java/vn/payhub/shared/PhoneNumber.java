package vn.payhub.shared;

import java.util.regex.Pattern;

/** Chuẩn hóa số di động Việt Nam về dạng 0xxxxxxxxx. */
public final class PhoneNumber {

    private static final Pattern MOBILE = Pattern.compile("0[35789]\\d{8}");

    private PhoneNumber() {
    }

    public static String normalize(String input) {
        String digits = input.replaceAll("[\\s.-]", "").replaceFirst("^(\\+84|84)(?=\\d{9}$)", "0");
        if (!MOBILE.matcher(digits).matches()) {
            throw ApiException.badRequest("INVALID_PHONE", "Số điện thoại không hợp lệ.");
        }
        return digits;
    }
}
