package vn.payhub.ledger;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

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

    record JournalView(String reference, String kind, Instant postedAt, List<EntryView> entries) {
    }

    /** @param side D là Nợ, C là Có */
    record EntryView(String account, String side, Money amount, Money balanceAfter) {
    }

    Health check();

    /** Mọi bút toán của một giao dịch: lần rút tiền có hai, lúc giữ và lúc chốt. */
    List<JournalView> journalsOf(String transactionReference);

    /** Tổng tiền PayHub đang nợ khách. */
    Money walletTotal();

    /** Số dư = số chốt cuối ngày gần nhất + các dòng sổ phát sinh sau đó. */
    Money systemBalance(SystemAccount account);

    /** Chốt số dư tài khoản hệ thống cuối ngày. Ngày đã chốt thì bỏ qua. */
    void closeDay(LocalDate date);
}
