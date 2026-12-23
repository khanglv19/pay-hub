package vn.payhub.observability.internal;

import java.time.Duration;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;

import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Không đặt PAYHUB_LOGHUB_API_KEY thì PayHub chỉ ghi log ra màn hình như bình thường. */
@Configuration(proxyBeanMethods = false)
class LogHubConfiguration {

    @Bean(initMethod = "start", destroyMethod = "")
    @ConditionalOnExpression("!'${payhub.loghub.api-key:}'.isBlank()")
    LogHubAppender logHubAppender(@Value("${payhub.loghub.url}") String url,
            @Value("${payhub.loghub.api-key}") String apiKey) {
        LoggerContext context = (LoggerContext) LoggerFactory.getILoggerFactory();
        LogHubAppender appender = new LogHubAppender(url, apiKey, Duration.ofSeconds(1));
        appender.setContext(context);
        appender.setName("LOGHUB");
        context.getLogger(Logger.ROOT_LOGGER_NAME).addAppender(appender);
        return appender;
    }
}
