package vn.payhub.ledger;

import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

import vn.payhub.ledger.AccountRef.SystemAccount;
import vn.payhub.shared.Money;

class JournalRequestTest {

    @Test
    void rejectsUnbalancedJournal() {
        assertThatIllegalArgumentException().isThrownBy(() -> JournalRequest.of("X", "TEST")
                .debit(AccountRef.wallet(1), Money.of(1000))
                .credit(SystemAccount.FEE_REVENUE, Money.of(999))
                .build());
    }

    @Test
    void rejectsZeroAmountLine() {
        assertThatIllegalArgumentException().isThrownBy(() -> JournalRequest.of("X", "TEST")
                .debit(AccountRef.wallet(1), Money.ZERO));
    }

    @Test
    void moneyHasNoFractionOfADong() {
        assertThatIllegalArgumentException().isThrownBy(() -> new Money(new BigDecimal("1000.5")));
    }
}
