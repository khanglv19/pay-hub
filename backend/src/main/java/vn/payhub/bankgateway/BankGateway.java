package vn.payhub.bankgateway;

import java.util.Optional;

public interface BankGateway {

    Optional<LinkedAccount> linkedAccount(long userId);

    /**
     * Xếp lệnh vào hàng đợi trong transaction của bên gọi. Lệnh chỉ được gửi sau khi transaction commit; kết quả trả
     * về qua {@link BankOrderCompleted} hoặc {@link BankOrderStuck}.
     */
    void submit(BankOrder order);

    /** Gắn sẵn một liên kết mà không hỏi ngân hàng, chỉ dùng cho dữ liệu demo và test. */
    void provisionLink(long userId, String bankCode, String accountNo, String linkToken);
}
