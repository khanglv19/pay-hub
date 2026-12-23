package vn.payhub.shared;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;

/** Giới hạn số lần gọi theo khóa, đếm trong bộ nhớ của một tiến trình backend. */
@Component
public class RateLimiter {

    private static final int MAX_KEYS = 10_000;

    private final Map<String, Deque<Instant>> hits = new ConcurrentHashMap<>();
    private final Clock clock;

    RateLimiter(Clock clock) {
        this.clock = clock;
    }

    public void check(String key, int limit, Duration window) {
        Instant now = clock.instant();
        Instant from = now.minus(window);
        if (hits.size() > MAX_KEYS) {
            hits.values().removeIf(times -> {
                synchronized (times) {
                    return times.isEmpty() || times.peekLast().isBefore(from);
                }
            });
        }
        Deque<Instant> times = hits.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (times) {
            while (!times.isEmpty() && times.peekFirst().isBefore(from)) {
                times.removeFirst();
            }
            if (times.size() >= limit) {
                throw ApiException.tooManyRequests("Bạn thao tác quá nhanh, vui lòng thử lại sau ít phút.");
            }
            times.addLast(now);
        }
    }
}
