package vn.banksim;

import java.net.URI;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("bank")
record BankProperties(String apiKey, String webhookSecret, URI webhookUrl, boolean demo, Faults faults) {

    /**
     * Các tỷ lệ tính theo phần trăm.
     *
     * @param refuse           từ chối kết nối, lệnh chưa được ghi nhận
     * @param timeout          đã nhận lệnh nhưng không kịp trả lời
     * @param lostWebhook      không bao giờ gửi webhook
     * @param duplicateWebhook gửi một webhook hai lần
     * @param lateWebhook      gửi webhook trễ 30 giây
     * @param delayMillis      thời gian xử lý một lệnh
     * @param statementErrors  cài lỗi vào sao kê
     */
    record Faults(int refuse, int timeout, int lostWebhook, int duplicateWebhook, int lateWebhook, int delayMillis,
            boolean statementErrors) {
    }
}
