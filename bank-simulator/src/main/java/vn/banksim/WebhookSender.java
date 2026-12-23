package vn.banksim;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import tools.jackson.databind.json.JsonMapper;

/** Báo kết quả lệnh cho PayHub, ký bằng HMAC-SHA256 trên "thời gian.nội dung". Gửi lỗi thì thử lại tối đa 5 lần. */
@Component
class WebhookSender {

    private static final Logger log = LoggerFactory.getLogger(WebhookSender.class);
    private static final int MAX_ATTEMPTS = 5;

    private record Pending(long id, String eventId, String reference, int attempts) {
    }

    private final JdbcClient jdbc;
    private final Orders orders;
    private final BankProperties properties;
    private final JsonMapper json;
    private final RestClient http;

    WebhookSender(JdbcClient jdbc, Orders orders, BankProperties properties, JsonMapper json) {
        this.jdbc = jdbc;
        this.orders = orders;
        this.properties = properties;
        this.json = json;
        JdkClientHttpRequestFactory requests = new JdkClientHttpRequestFactory();
        requests.setReadTimeout(Duration.ofSeconds(5));
        this.http = RestClient.builder().requestFactory(requests).build();
    }

    @Scheduled(fixedDelay = 200)
    void sendDue() {
        List<Pending> due = jdbc.sql("""
                SELECT id, event_id, reference, attempts FROM webhooks
                WHERE NOT done AND send_at <= ? ORDER BY send_at LIMIT 100""")
                .param(Instant.now().atOffset(ZoneOffset.UTC))
                .query(Pending.class).list();
        due.parallelStream().forEach(this::send);
    }

    private void send(Pending webhook) {
        Orders.Order order = orders.find(webhook.reference()).orElseThrow();
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("eventId", webhook.eventId());
        payload.put("reference", order.reference());
        payload.put("amount", order.amount());
        payload.put("status", order.status());
        payload.put("reason", order.reason());
        String body = json.writeValueAsString(payload);
        String timestamp = Long.toString(Instant.now().getEpochSecond());
        boolean done;
        try {
            http.post().uri(properties.webhookUrl())
                    .contentType(MediaType.APPLICATION_JSON)
                    .header("X-Bank-Timestamp", timestamp)
                    .header("X-Bank-Signature", sign(timestamp + "." + body))
                    .body(body.getBytes(StandardCharsets.UTF_8))
                    .retrieve().toBodilessEntity();
            done = true;
        } catch (RestClientException e) {
            log.warn("Webhook {} lỗi: {}", webhook.reference(), e.getMessage());
            done = webhook.attempts() + 1 >= MAX_ATTEMPTS;
        }
        jdbc.sql("UPDATE webhooks SET done = ?, attempts = attempts + 1, send_at = ? WHERE id = ?")
                .params(done, Instant.now().plusSeconds(2L << webhook.attempts()).atOffset(ZoneOffset.UTC), webhook.id())
                .update();
    }

    private String sign(String content) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(properties.webhookSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(content.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
