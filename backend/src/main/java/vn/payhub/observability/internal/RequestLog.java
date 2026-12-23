package vn.payhub.observability.internal;

import java.io.IOException;
import java.util.UUID;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.slf4j.event.Level;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.context.RequestAttributeSecurityContextRepository;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerMapping;

/**
 * Mỗi request API một dòng log, kèm mã theo dõi có trong mọi log của request đó. Mã cũng trả về ở header
 * {@code X-Trace-Id} để đối chiếu khi khách báo lỗi. Không ghi nội dung request vì có PIN và mật khẩu.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
class RequestLog extends OncePerRequestFilter {

    static final String TRACE_ID = "traceId";
    private static final long SLOW_MILLIS = 2_000;
    /** Bộ lọc này nằm ngoài Spring Security nên phải đọc người dùng từ thuộc tính của request. */
    private static final RequestAttributeSecurityContextRepository SECURITY =
            new RequestAttributeSecurityContextRepository();
    private static final Logger log = LoggerFactory.getLogger(RequestLog.class);

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith("/api/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String traceId = UUID.randomUUID().toString().replace("-", "");
        long start = System.nanoTime();
        MDC.put(TRACE_ID, traceId);
        response.setHeader("X-Trace-Id", traceId);
        try {
            chain.doFilter(request, response);
        } finally {
            write(request, response.getStatus(), (System.nanoTime() - start) / 1_000_000);
            MDC.remove(TRACE_ID);
        }
    }

    private static void write(HttpServletRequest request, int status, long millis) {
        // Ghi mẫu đường dẫn chứ không ghi đường dẫn thật, vì tham số có thể là số điện thoại.
        Object route = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
        Authentication user = SECURITY.loadDeferredContext(request).get().getAuthentication();
        Level level = status >= 500 ? Level.ERROR : millis >= SLOW_MILLIS ? Level.WARN : Level.INFO;
        log.atLevel(level)
                .addKeyValue("method", request.getMethod())
                .addKeyValue("route", route == null ? "không khớp" : route)
                .addKeyValue("status", status)
                .addKeyValue("durationMs", millis)
                .addKeyValue("userId", user == null ? "" : user.getName())
                .log("{} {} trả {} trong {} ms", request.getMethod(), route == null ? "(không khớp)" : route, status, millis);
    }
}
