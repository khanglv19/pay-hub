package vn.payhub.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.testcontainers.oracle.OracleContainer;
import org.testcontainers.utility.MountableFile;

@TestConfiguration(proxyBeanMethods = false)
class TestEnvironment {

    /** Dùng đúng script tạo user của docker-compose, nên test cũng chạy với quyền hạn chế của PAYHUB_APP. */
    @Bean
    OracleContainer oracle() {
        return new OracleContainer("gvenzl/oracle-free:slim-faststart")
                .withEnv("PAYHUB_OWNER_PASSWORD", "owner_test")
                .withEnv("PAYHUB_APP_PASSWORD", "app_test")
                .withCopyFileToContainer(MountableFile.forHostPath("../deploy/oracle-init/01-users.sh", 0755),
                        "/container-entrypoint-initdb.d/01-users.sh");
    }

    @Bean
    DynamicPropertyRegistrar properties(OracleContainer oracle, FakeBank bank) {
        return registry -> {
            registry.add("spring.datasource.url",
                    () -> "jdbc:oracle:thin:@//" + oracle.getHost() + ":" + oracle.getOraclePort() + "/FREEPDB1");
            registry.add("spring.datasource.password", () -> "app_test");
            registry.add("spring.flyway.password", () -> "owner_test");
            registry.add("payhub.jwt-secret", () -> "test-secret-test-secret-test-secret");
            registry.add("payhub.data-key", () -> "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=");
            registry.add("payhub.bank.url", bank::url);
            registry.add("payhub.bank.api-key", () -> "test-bank-key");
            registry.add("payhub.bank.webhook-secret", () -> FakeBank.WEBHOOK_SECRET);
            // Test bắn hàng chục giao dịch từ một ví.
            registry.add("payhub.step-up.burst-count", () -> "60");
            registry.add("payhub.bank.poll-interval", () -> "100ms");
        };
    }

    @Bean
    @Primary
    TestClock testClock() {
        return new TestClock();
    }

    @Bean
    @Primary
    RecordingMailSender mailSender() {
        return new RecordingMailSender();
    }

    @Bean
    FakeBank fakeBank() {
        return new FakeBank();
    }

    @Bean
    Wallets wallets() {
        return new Wallets();
    }
}
