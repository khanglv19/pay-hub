package vn.payhub.observability.internal;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.ThrowableProxyUtil;
import ch.qos.logback.core.AppenderBase;

import tools.jackson.databind.json.JsonMapper;

/**
 * Gom log thành lô rồi gửi sang LogHub ở một luồng riêng. Luồng xử lý giao dịch không bao giờ phải chờ:
 * LogHub chậm hay tắt thì log nằm trong hàng đợi, đầy thì bỏ bớt và báo lại số đã bỏ khi nối được.
 */
class LogHubAppender extends AppenderBase<ILoggingEvent> {

    /** LogHub đọc các trường này, thời gian dạng ISO-8601. */
    record Event(String timestamp, String level, String messageTemplate, String message, String exception,
            String traceId, Map<String, Object> properties) {
    }

    private static final int QUEUE_SIZE = 10_000;
    private static final int BATCH_SIZE = 200;
    private static final Duration FLUSH_EVERY = Duration.ofSeconds(1);
    private static final Duration MAX_BACKOFF = Duration.ofSeconds(30);
    private static final Duration TIMEOUT = Duration.ofSeconds(5);

    private final URI endpoint;
    private final String apiKey;
    private final Duration firstBackoff;
    private final BlockingQueue<Event> queue = new ArrayBlockingQueue<>(QUEUE_SIZE);
    private final AtomicLong dropped = new AtomicLong();
    private final JsonMapper json = JsonMapper.builder().build();
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(TIMEOUT).build();
    private Thread sender;

    LogHubAppender(String url, String apiKey, Duration firstBackoff) {
        this.endpoint = URI.create(url.replaceAll("/+$", "") + "/api/v1/logs");
        this.apiKey = apiKey;
        this.firstBackoff = firstBackoff;
    }

    @Override
    public void start() {
        super.start();
        sender = Thread.ofPlatform().name("loghub-sender").daemon().start(this::sendLoop);
    }

    /** Khi tắt ứng dụng: gửi nốt phần còn lại một lần, không chờ LogHub quá vài giây. */
    @Override
    public void stop() {
        super.stop();
        sender.interrupt();
        try {
            sender.join(TIMEOUT.plusSeconds(1));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @Override
    protected void append(ILoggingEvent event) {
        if (!queue.offer(toEvent(event))) {
            dropped.incrementAndGet();
        }
    }

    private static Event toEvent(ILoggingEvent event) {
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("SourceContext", event.getLoggerName());
        properties.put("ThreadName", event.getThreadName());
        if (event.getKeyValuePairs() != null) {
            event.getKeyValuePairs().forEach(pair -> properties.put(pair.key,
                    pair.value instanceof Number || pair.value instanceof Boolean ? pair.value
                            : LogMasker.mask(String.valueOf(pair.value))));
        }
        String exception = event.getThrowableProxy() == null ? null
                : LogMasker.mask(ThrowableProxyUtil.asString(event.getThrowableProxy()));
        return new Event(Instant.ofEpochMilli(event.getTimeStamp()).toString(), levelOf(event), event.getMessage(),
                LogMasker.mask(event.getFormattedMessage()), exception, event.getMDCPropertyMap().get(RequestLog.TRACE_ID),
                properties);
    }

    private static String levelOf(ILoggingEvent event) {
        return switch (event.getLevel().toInt()) {
            case ch.qos.logback.classic.Level.ERROR_INT -> "Error";
            case ch.qos.logback.classic.Level.WARN_INT -> "Warning";
            case ch.qos.logback.classic.Level.INFO_INT -> "Information";
            default -> "Debug";
        };
    }

    private void sendLoop() {
        List<Event> batch = new ArrayList<>(BATCH_SIZE);
        Duration backoff = firstBackoff;
        while (isStarted()) {
            try {
                if (batch.isEmpty()) {
                    fill(batch);
                }
                if (batch.isEmpty()) {
                    continue;
                }
                if (send(batch)) {
                    batch.clear();
                    backoff = firstBackoff;
                } else {
                    Thread.sleep(backoff);
                    backoff = backoff.multipliedBy(2).compareTo(MAX_BACKOFF) > 0 ? MAX_BACKOFF : backoff.multipliedBy(2);
                }
            } catch (InterruptedException e) {
                break;
            }
        }
        flushOnce(batch);
    }

    private void fill(List<Event> batch) throws InterruptedException {
        Event first = queue.poll(FLUSH_EVERY.toMillis(), TimeUnit.MILLISECONDS);
        if (first != null) {
            batch.add(first);
            queue.drainTo(batch, BATCH_SIZE - 2);
        }
        long count = dropped.getAndSet(0);
        if (count > 0) {
            batch.add(new Event(Instant.now().toString(), "Warning", null,
                    "Đã bỏ " + count + " log vì LogHub không nhận kịp", null, null,
                    Map.of("SourceContext", LogHubAppender.class.getName())));
        }
    }

    /** @return false nếu nên thử lại sau. Lỗi 4xx (trừ 429) có gửi lại cũng vậy nên bỏ cả lô. */
    private boolean send(List<Event> batch) throws InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(endpoint)
                .timeout(TIMEOUT)
                .header("Content-Type", "application/json")
                .header("X-Api-Key", apiKey)
                .POST(HttpRequest.BodyPublishers.ofByteArray(json.writeValueAsBytes(batch)))
                .build();
        try {
            int status = http.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
            if (status >= 400 && status < 500 && status != 429) {
                addWarn("LogHub từ chối log, mã " + status + ". Kiểm tra PAYHUB_LOGHUB_API_KEY.");
                return true;
            }
            return status < 400;
        } catch (IOException e) {
            return false;
        }
    }

    private void flushOnce(List<Event> batch) {
        queue.drainTo(batch, BATCH_SIZE - batch.size());
        if (!batch.isEmpty()) {
            try {
                send(batch);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }
}
