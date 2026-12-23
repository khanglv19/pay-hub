package vn.payhub.ledger;

import java.util.Collection;

import vn.payhub.shared.Money;

public interface Ledger {

    void openWallet(long userId);

    Money walletBalance(long userId);

    /**
     * Khóa các ví theo thứ tự id tăng dần rồi giữ khóa tới hết transaction của bên gọi.
     * Gọi trước khi kiểm tra bất cứ điều gì phụ thuộc số dư hoặc hạn mức.
     */
    void lockWallets(Collection<Long> userIds);

    /**
     * Ghi một bút toán. Phải chạy trong transaction của bên gọi để giao dịch và sổ cái cùng thành công
     * hoặc cùng bị hủy.
     *
     * @throws InsufficientFundsException nếu một ví sẽ bị âm
     */
    void post(JournalRequest request);
}
