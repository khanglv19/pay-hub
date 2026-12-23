package vn.payhub.bankgateway.internal;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import vn.payhub.bankgateway.internal.BankClient.BankRejectedException;
import vn.payhub.bankgateway.internal.BankClient.BankUnavailableException;
import vn.payhub.bankgateway.internal.BankClient.OrderResult;
import vn.payhub.bankgateway.internal.BankOrders.DueOrder;

/** Gửi lệnh mới và hỏi lại lệnh cũ chưa có kết quả. */
@Component
class BankOrderWorker {

    private static final Logger log = LoggerFactory.getLogger(BankOrderWorker.class);

    private final BankOrders orders;
    private final BankClient bank;
    private final LinkedAccounts linkedAccounts;

    BankOrderWorker(BankOrders orders, BankClient bank, LinkedAccounts linkedAccounts) {
        this.orders = orders;
        this.bank = bank;
        this.linkedAccounts = linkedAccounts;
    }

    @Scheduled(fixedDelayString = "${payhub.bank.poll-interval}")
    void run() {
        List<DueOrder> due = orders.takeDue();
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            due.forEach(order -> executor.submit(() -> attempt(order)));
        }
    }

    /**
     * Từ lần thứ hai phải hỏi trước, chỉ gửi lại khi ngân hàng nói chưa từng nhận. Hết giờ chờ hay lỗi mạng thì để yên:
     * ngân hàng có thể đã chuyển tiền rồi.
     */
    private void attempt(DueOrder order) {
        try {
            Optional<OrderResult> known = order.attempts() == 0 ? Optional.empty() : bank.inquire(order.reference());
            OrderResult result = known.orElseGet(() -> bank.send(order.reference(), order.kind(),
                    linkedAccounts.token(order.linkedAccountId()), order.amount()));
            switch (result.status()) {
                case "SUCCEEDED" -> orders.complete(order.reference(), true, null);
                case "FAILED" -> orders.complete(order.reference(), false, result.reason());
                default -> log.debug("Lệnh {} đang được ngân hàng xử lý", order.reference());
            }
        } catch (BankRejectedException e) {
            orders.complete(order.reference(), false, e.code());
        } catch (BankUnavailableException e) {
            log.warn("Lệnh {} chưa rõ kết quả (lần {}): {}", order.reference(), order.attempts() + 1, e.getMessage());
        } catch (RuntimeException e) {
            log.error("Lệnh {} xử lý lỗi", order.reference(), e);
        }
    }
}
