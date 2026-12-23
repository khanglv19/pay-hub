package vn.payhub.ledger;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

import vn.payhub.support.IntegrationTest;
import vn.payhub.support.Wallets;

@IntegrationTest
class LedgerPermissionsTest {

    @Autowired
    JdbcClient jdbc;
    @Autowired
    Wallets wallets;

    @ParameterizedTest
    @ValueSource(strings = {
            "UPDATE lg_entries SET amount = amount + 1",
            "DELETE FROM lg_entries",
            "UPDATE lg_journals SET kind = 'X'",
            "DELETE FROM lg_journals",
            "DELETE FROM lg_accounts",
            "UPDATE bo_audit_logs SET detail = NULL",
            "DELETE FROM bo_audit_logs" })
    void applicationUserCannotRewriteTheLedger(String sql) {
        wallets.create(1_000);

        // ORA-41900: thiếu quyền trên bảng
        assertThatThrownBy(() -> jdbc.sql(sql).update()).rootCause().hasMessageContaining("privilege");
    }
}
