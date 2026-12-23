package vn.banksim;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import vn.banksim.BankProperties.Faults;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:bank", "bank.api-key=key", "bank.webhook-secret=secret", "bank.demo=true",
        "bank.webhook-url=http://localhost:1/", "bank.faults.delay-millis=0" })
@AutoConfigureMockMvc
class BankSimulatorTest {

    private static final String TOKEN = "demo-link-0901000001";

    @Autowired
    Orders orders;
    @Autowired
    Accounts accounts;
    @Autowired
    Statements statements;
    @Autowired
    FaultInjector faults;
    @Autowired
    MockMvcTester mvc;

    @Test
    void sameReferenceMovesMoneyOnce() {
        long before = accounts.escrowBalance();
        String reference = UUID.randomUUID().toString();
        orders.accept(reference, "DEBIT", TOKEN, 100_000);
        orders.processDue();
        orders.accept(reference, "DEBIT", TOKEN, 100_000);
        orders.processDue();

        assertThat(accounts.escrowBalance()).isEqualTo(before + 100_000);
        assertThatThrownBy(() -> orders.accept(reference, "DEBIT", TOKEN, 200_000)).hasMessage("REFERENCE_REUSED");
    }

    @Test
    void statementCarriesThreeStableErrors() {
        for (int i = 0; i < 4; i++) {
            orders.accept(UUID.randomUUID().toString(), "DEBIT", TOKEN, 10_000);
        }
        orders.processDue();
        faults.change(new Faults(0, 0, 0, 0, 0, 0, true));
        LocalDate today = LocalDate.now(BankSimulatorApplication.VIETNAM);

        String first = statements.csv(today);

        assertThat(statements.csv(today)).isEqualTo(first);
        assertThat(statements.errors(today)).extracting(Statements.InjectedError::kind)
                .containsExactlyInAnyOrder(Statements.ErrorKind.values());
    }

    @Test
    void linkNeedsTheRightOwner() {
        assertThatThrownBy(() -> accounts.requestLink("SONGHONG", "0010000001", "Trần Văn Khác")).hasMessage("NAME_MISMATCH");
        assertThat(Accounts.normalizeName("  Đỗ  Thị Bưởi ")).isEqualTo("DO THI BUOI");
    }

    @Test
    void apiNeedsKeyAndConsoleRenders() {
        assertThat(mvc.get().uri("/api/escrow")).hasStatus(401);
        assertThat(mvc.get().uri("/api/escrow").header("X-Api-Key", "key")).hasStatusOk();
        assertThat(mvc.get().uri("/")).hasStatusOk().bodyText().contains("NGUYEN VAN AN");
    }
}
