package vn.payhub.bankgateway.internal;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.sql.Types;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HexFormat;
import java.util.Optional;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import vn.payhub.bankgateway.BankRecords.OrderRecord;
import vn.payhub.shared.ApiException;
import vn.payhub.shared.Money;
import vn.payhub.shared.PayHubProperties;

/** Nhận kết quả từ ngân hàng. Chữ ký và thời gian được kiểm tra trước khi đọc nội dung. */
@RestController
class WebhookController {

    private static final Logger log = LoggerFactory.getLogger(WebhookController.class);
    private static final Duration MAX_SKEW = Duration.ofMinutes(5);

    record Payload(String eventId, String reference, Money amount, String status, String reason) {
    }

    private final BankOrders orders;
    private final JdbcClient jdbc;
    private final JsonMapper json;
    private final PayHubProperties properties;
    private final Clock clock;

    WebhookController(BankOrders orders, JdbcClient jdbc, JsonMapper json, PayHubProperties properties, Clock clock) {
        this.orders = orders;
        this.jdbc = jdbc;
        this.json = json;
        this.properties = properties;
        this.clock = clock;
    }

    @PostMapping("/api/v1/webhooks/bank")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void receive(@RequestHeader("X-Bank-Timestamp") String timestamp,
            @RequestHeader("X-Bank-Signature") String signature, @RequestBody byte[] bytes) {
        String body = new String(bytes, StandardCharsets.UTF_8);
        verify(timestamp, signature, body);
        Payload payload = parse(body);
        try {
            jdbc.sql("""
                    INSERT INTO bk_webhooks (event_id, reference, body, received_at)
                    VALUES (:eventId, :reference, :body, :now)""")
                    .param("eventId", payload.eventId())
                    .param("reference", payload.reference())
                    .param("body", body)
                    .param("now", clock.instant().atOffset(ZoneOffset.UTC), Types.TIMESTAMP_WITH_TIMEZONE)
                    .update();
        } catch (DuplicateKeyException e) {
            return;
        }
        Optional<OrderRecord> order = orders.find(payload.reference());
        if (order.isEmpty() || !order.get().amount().equals(payload.amount())) {
            // Không đổi gì; sai lệch thật sẽ lộ ra khi đối soát.
            log.error("Webhook {} không khớp lệnh nào của PayHub", payload.reference());
            return;
        }
        switch (payload.status()) {
            case "SUCCEEDED" -> orders.complete(payload.reference(), true, null);
            case "FAILED" -> orders.complete(payload.reference(), false, payload.reason());
            default -> log.warn("Webhook {} có trạng thái lạ: {}", payload.reference(), payload.status());
        }
    }

    private void verify(String timestamp, String signature, String body) {
        try {
            Duration skew = Duration.between(Instant.ofEpochSecond(Long.parseLong(timestamp)), clock.instant()).abs();
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(properties.bank().webhookSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] expected = mac.doFinal((timestamp + "." + body).getBytes(StandardCharsets.UTF_8));
            if (skew.compareTo(MAX_SKEW) <= 0 && MessageDigest.isEqual(expected, HexFormat.of().parseHex(signature))) {
                return;
            }
        } catch (IllegalArgumentException | java.time.DateTimeException e) {
            // Header sai định dạng thì xử lý như chữ ký sai.
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
        throw ApiException.unauthorized("INVALID_SIGNATURE", "Chữ ký không hợp lệ.");
    }

    private Payload parse(String body) {
        try {
            Payload payload = json.readValue(body, Payload.class);
            if (payload.eventId() != null && payload.reference() != null && payload.amount() != null
                    && payload.status() != null) {
                return payload;
            }
        } catch (JacksonException e) {
            // Rơi xuống lỗi chung bên dưới.
        }
        throw ApiException.badRequest("INVALID_INPUT", "Nội dung webhook không đúng định dạng.");
    }
}
