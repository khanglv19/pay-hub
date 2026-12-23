package vn.payhub.ledger;

import java.time.LocalDate;

import vn.payhub.ledger.AccountRef.SystemAccount;
import vn.payhub.shared.Money;

/** Kiểm tra sổ và số dư tài khoản hệ thống. Chỉ đọc bút toán, không ghi. */
public interface LedgerAudit {

    /**
     * @param unbalancedJournals số bút toán có tổng Nợ khác tổng Có, đúng ra phải là 0
     * @param driftedWallets số ví có số dư khác tổng các dòng sổ, đúng ra phải là 0
     */
    record Health(int unbalancedJournals, int driftedWallets, Money walletTotal) {
    }

    Health check();

    /** Số dư = số chốt cuối ngày gần nhất + các dòng sổ phát sinh sau đó. */
    Money systemBalance(SystemAccount account);

    /** Chốt số dư tài khoản hệ thống cuối ngày. Ngày đã chốt thì bỏ qua. */
    void closeDay(LocalDate date);
}
