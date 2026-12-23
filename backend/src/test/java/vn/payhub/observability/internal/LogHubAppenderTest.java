package vn.payhub.observability.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import com.sun.net.httpserver.HttpServer;

import org.awaitility.Awaitility;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;

class LogHubAppenderTest {

    private final List<String> received = new CopyOnWriteArrayList<>();
    private final LoggerContext context = new LoggerContext();
    private final Logger log = context.getLogger("vn.payhub.test");
    private HttpServer server;
    private LogHubAppender appender;
    private volatile int answer = 202;

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/v1/logs", exchange -> {
            String body = new String(exchange.getRequestBody().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            if (answer == 202 && "khoa-thu".equals(exchange.getRequestHeaders().getFirst("X-Api-Key"))) {
                received.add(body);
            }
            exchange.sendResponseHeaders(answer, -1);
            exchange.close();
        });
        server.start();
        context.setMDCAdapter(MDC.getMDCAdapter());
        appender = new LogHubAppender("http://127.0.0.1:" + server.getAddress().getPort() + "/", "khoa-thu",
                Duration.ofMillis(50));
        appender.setContext(context);
        appender.start();
        log.addAppender(appender);
    }

    @AfterEach
    void stop() {
        appender.stop();
        server.stop(0);
    }

    @Test
    void sendsMaskedLogsWithTraceAndProperties() {
        MDC.put(RequestLog.TRACE_ID, "abc123");
        try {
            log.atWarn().addKeyValue("durationMs", 1234567890123L).addKeyValue("phone", "0901000001")
                    .setCause(new IllegalStateException("tài khoản 0010000001"))
                    .log("Khách {} email {} lỗi ở {}", "0901000001", "khach.hang@example.com", "PH261223K5D5S45GE9");
        } finally {
            MDC.remove(RequestLog.TRACE_ID);
        }
        Awaitility.await().until(() -> !received.isEmpty());
        assertThat(received.getFirst())
                .contains("\"level\":\"Warning\"", "\"traceId\":\"abc123\"", "\"durationMs\":1234567890123",
                        "\"phone\":\"090****001\"", "Khách 090****001 email k***@example.com lỗi ở PH261223K5D5S45GE9",
                        "\"messageTemplate\":\"Khách {} email {} lỗi ở {}\"", "IllegalStateException")
                .doesNotContain("0901000001", "0010000001", "khach.hang");
    }

    @Test
    void keepsLogsWhileLogHubIsDownAndNeverBlocksTheCaller() {
        answer = 503;
        long start = System.nanoTime();
        for (int i = 0; i < 12_000; i++) {
            log.info("Dòng {}", i);
        }
        // 12.000 log khi LogHub hỏng: người ghi log không phải chờ gửi.
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(3));
        answer = 202;
        Awaitility.await().until(() -> received.stream().anyMatch(body -> body.contains("log vì LogHub không nhận kịp")));
        assertThat(received.getFirst()).contains("Dòng 0\"");
    }

    @Test
    void flushesWhenTheApplicationStops() {
        log.info("Dòng cuối");
        appender.stop();
        assertThat(received).anyMatch(body -> body.contains("Dòng cuối"));
    }
}
