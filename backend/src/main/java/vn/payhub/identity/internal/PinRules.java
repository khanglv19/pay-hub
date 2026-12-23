package vn.payhub.identity.internal;

import vn.payhub.shared.ApiException;

final class PinRules {

    private PinRules() {
    }

    /** Chặn PIN toàn số giống nhau (111111) hoặc dãy liên tiếp (123456, 654321). */
    static void requireStrong(String pin) {
        int step = pin.charAt(1) - pin.charAt(0);
        boolean predictable = Math.abs(step) <= 1;
        for (int i = 2; i < pin.length() && predictable; i++) {
            predictable = pin.charAt(i) - pin.charAt(i - 1) == step;
        }
        if (predictable) {
            throw ApiException.unprocessable("WEAK_PIN", "Mã PIN này quá dễ đoán, vui lòng chọn mã khác.");
        }
    }
}
