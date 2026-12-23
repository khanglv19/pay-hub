package vn.payhub.observability.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.stream.Collectors;

import com.jayway.jsonpath.JsonPath;

import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;

import vn.payhub.identity.UserInfo;
import vn.payhub.support.IntegrationTest;
import vn.payhub.support.Wallets;

@IntegrationTest
class RequestLogTest {

    @Autowired
    MockMvcTester mvc;
    @Autowired
    Wallets wallets;

    @Test
    void logsWhoCalledWhatWithoutPersonalDataInThePath() throws Exception {
        UserInfo user = wallets.create(0);
        String token = JsonPath.read(mvc.post().uri("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"phone\":\"%s\",\"password\":\"%s\"}".formatted(user.phone(), Wallets.PASSWORD))
                .exchange().getResponse().getContentAsString(), "$.accessToken");

        ListAppender<ILoggingEvent> lines = new ListAppender<>();
        Logger logger = (Logger) LoggerFactory.getLogger(RequestLog.class);
        lines.start();
        logger.addAppender(lines);
        MvcTestResult result;
        try {
            result = mvc.get().uri("/api/v1/recipients?phone=" + user.phone()).header("Authorization", "Bearer " + token)
                    .exchange();
        } finally {
            logger.detachAppender(lines);
        }

        ILoggingEvent line = lines.list.getFirst();
        Map<String, String> values = line.getKeyValuePairs().stream()
                .collect(Collectors.toMap(pair -> pair.key, pair -> String.valueOf(pair.value)));
        assertThat(values).containsEntry("userId", Long.toString(user.id())).containsEntry("route", "/api/v1/recipients")
                .containsEntry("status", "200");
        assertThat(line.getFormattedMessage()).doesNotContain(user.phone());
        assertThat(result.getResponse().getHeader("X-Trace-Id")).isEqualTo(line.getMDCPropertyMap().get("traceId"));
    }
}
