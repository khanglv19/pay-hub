package vn.payhub.support;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import tools.jackson.databind.json.JsonMapper;

/** Ngân hàng trong bộ nhớ, nói đúng API của bank-simulator. Mỗi tài khoản có một kịch bản riêng do test đặt. */
public class FakeBank implements AutoCloseable {

    public static final String WEBHOOK_SECRET = "test-webhook-secret";
    public static final String LINK_OTP = "424242";

    /**
     * @param refuseFirst số lần đầu trả 503 mà không nhận lệnh
     * @param dropFirst số lần tiếp theo nhận lệnh nhưng ngắt kết nối, không trả lời
     * @param result kết quả khi được hỏi lại: PROCESSING nghĩa là chỉ báo qua webhook
     */
    public record Script(int refuseFirst, int dropFirst, String result, String reason) {

        public static final Script SILENT = new Script(0, 0, "PROCESSING", null);

        public static Script succeeds() {
            return new Script(0, 0, "SUCCEEDED", null);
        }

        public static Script fails(String reason) {
            return new Script(0, 0, "FAILED", reason);
        }

        public Script withTrouble(int refuse, int drop) {
            return new Script(refuse, drop, result, reason);
        }
    }

    public record Order(String reference, String kind, String linkToken, long amount) {
    }

    public record Webhook(String timestamp, String signature, String body) {
    }

    private final JsonMapper json = JsonMapper.shared();
    private final HttpServer server;
    private final Map<String, Script> scripts = new ConcurrentHashMap<>();
    private final Map<String, Order> orders = new ConcurrentHashMap<>();
    private final Map<String, AtomicInteger> sends = new ConcurrentHashMap<>();
    private final Map<LocalDate, String> statements = new ConcurrentHashMap<>();

    public FakeBank() {
        try {
            server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.createContext("/api/", this::handle);
        server.start();
    }

    public String url() {
        return "http://localhost:" + server.getAddress().getPort();
    }

    public void script(String linkToken, Script script) {
        scripts.put(linkToken, script);
    }

    /** Lệnh ngân hàng đã nhận, mỗi mã tham chiếu một lệnh dù được gửi bao nhiêu lần. */
    public Order order(String reference) {
        return orders.get(reference);
    }

    public int timesSent(String reference) {
        return sends.getOrDefault(reference, new AtomicInteger()).get();
    }

    public void statement(LocalDate date, List<String> lines) {
        statements.put(date, "reference,kind,amount,completed_at\n" + String.join("\n", lines) + "\n");
    }

    public Webhook webhook(String eventId, String reference, long amount, String status, String reason, long epochSecond) {
        Map<String, Object> payload = new java.util.HashMap<>(Map.of("eventId", eventId, "reference", reference,
                "amount", amount, "status", status));
        payload.put("reason", reason);
        String body = json.writeValueAsString(payload);
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(WEBHOOK_SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            String signature = HexFormat.of().formatHex(
                    mac.doFinal((epochSecond + "." + body).getBytes(StandardCharsets.UTF_8)));
            return new Webhook(String.valueOf(epochSecond), signature, body);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private void handle(HttpExchange exchange) throws IOException {
        String path = exchange.getRequestURI().getPath().substring("/api/".length());
        String[] parts = path.split("/");
        switch (parts[0]) {
            case "banks" -> reply(exchange, 200, Map.of("SONGHONG", "Ngân hàng Sông Hồng"));
            case "links" -> link(exchange, parts);
            case "orders" -> {
                if (parts.length == 2) {
                    inquire(exchange, parts[1]);
                } else {
                    send(exchange);
                }
            }
            case "statements" -> {
                String csv = statements.get(LocalDate.parse(parts[1]));
                if (csv == null) {
                    reply(exchange, 503, Map.of("code", "BANK_BUSY"));
                } else {
                    replyBytes(exchange, 200, "text/csv;charset=UTF-8", csv.getBytes(StandardCharsets.UTF_8));
                }
            }
            case "escrow" -> reply(exchange, 200, Map.of("balance", 1_000_000_000_000L));
            default -> reply(exchange, 404, Map.of("code", "NOT_FOUND"));
        }
    }

    private void link(HttpExchange exchange, String[] parts) throws IOException {
        Map<?, ?> body = json.readValue(exchange.getRequestBody().readAllBytes(), Map.class);
        if (parts.length == 1) {
            if ("0000000000".equals(body.get("accountNo"))) {
                reply(exchange, 422, Map.of("code", "NAME_MISMATCH"));
            } else {
                reply(exchange, 200, Map.of("linkId", UUID.randomUUID().toString()));
            }
        } else if (LINK_OTP.equals(body.get("otp"))) {
            reply(exchange, 200, Map.of("token", "token-" + parts[1]));
        } else {
            reply(exchange, 422, Map.of("code", "OTP_INCORRECT"));
        }
    }

    private void send(HttpExchange exchange) throws IOException {
        Order order = json.readValue(exchange.getRequestBody().readAllBytes(), Order.class);
        Script script = scripts.getOrDefault(order.linkToken(), Script.SILENT);
        int attempt = sends.computeIfAbsent(order.reference(), key -> new AtomicInteger()).incrementAndGet();
        if (attempt <= script.refuseFirst()) {
            reply(exchange, 503, Map.of("code", "BANK_BUSY"));
            return;
        }
        orders.putIfAbsent(order.reference(), order);
        if (attempt <= script.refuseFirst() + script.dropFirst()) {
            exchange.close();
            return;
        }
        reply(exchange, 202, result(order, "PROCESSING", null));
    }

    private void inquire(HttpExchange exchange, String reference) throws IOException {
        Order order = orders.get(reference);
        if (order == null) {
            reply(exchange, 404, Map.of("code", "ORDER_NOT_FOUND"));
            return;
        }
        Script script = scripts.getOrDefault(order.linkToken(), Script.SILENT);
        reply(exchange, 200, result(order, script.result(), script.reason()));
    }

    private static Map<String, Object> result(Order order, String status, String reason) {
        Map<String, Object> result = new java.util.HashMap<>(
                Map.of("reference", order.reference(), "amount", order.amount(), "status", status));
        result.put("reason", reason);
        return result;
    }

    private void reply(HttpExchange exchange, int status, Object body) throws IOException {
        replyBytes(exchange, status, "application/json", json.writeValueAsBytes(body));
    }

    private static void replyBytes(HttpExchange exchange, int status, String type, byte[] bytes) throws IOException {
        exchange.getResponseHeaders().set("Content-Type", type);
        exchange.sendResponseHeaders(status, bytes.length);
        try (exchange) {
            exchange.getResponseBody().write(bytes);
        }
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
