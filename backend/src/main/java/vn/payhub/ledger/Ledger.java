package vn.payhub.ledger;

import java.util.Collection;

import vn.payhub.shared.Money;

public interface Ledger {

    void openWallet(long userId);

    Money walletBalance(long userId);

    /**
     * Khóa các ví theo thứ tự id tăng dần rồi giữ khóa tới hết transaction của bên gọi. Ví bị khóa thì từ chối.
     * Gọi trước khi kiểm tra bất cứ điều gì phụ thuộc số dư hoặc hạn mức.
     */
    void lockWallets(Collection<Long> userIds);

    boolean isWalletLocked(long userId);

    /** Ví bị khóa không giao dịch được, nhưng tiền đang đi dở vẫn về. */
    void setWalletLocked(long userId, boolean locked);

    /**
     * Ghi một bút toán. Phải chạy trong transaction của bên gọi để giao dịch và sổ cái cùng thành công
     * hoặc cùng bị hủy. Không từ chối ví bị khóa: tiền đang đi dở vẫn phải về đúng chỗ. Giao dịch mới thì gọi
     * {@link #lockWallets} trước.
     *
     * @throws InsufficientFundsException nếu một ví sẽ bị âm
     */
    void post(JournalRequest request);
}
