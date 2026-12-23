package vn.payhub.observability.internal;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import vn.payhub.payment.TransactionFailed;
import vn.payhub.payment.TransactionSucceeded;

/**
 * Ghi log kết quả giao dịch sau khi commit. Không dùng {@code @TransactionalEventListener} vì Spring Modulith sẽ lưu
 * thêm một dòng EVENT_PUBLICATION cho mỗi giao dịch, trong khi mất một dòng log thì không sao.
 */
@Component
class TransactionLog {

    private static final Logger log = LoggerFactory.getLogger(TransactionLog.class);

    @EventListener
    void onSucceeded(TransactionSucceeded event) {
        afterCommit(() -> log.atInfo()
                .addKeyValue("reference", event.reference())
                .addKeyValue("type", event.type())
                .addKeyValue("amount", event.debited().value())
                .log("Giao dịch {} thành công, loại {}", event.reference(), event.type()));
    }

    @EventListener
    void onFailed(TransactionFailed event) {
        afterCommit(() -> log.atWarn()
                .addKeyValue("reference", event.reference())
                .log("Giao dịch {} thất bại: {}", event.reference(), event.reason()));
    }

    private static void afterCommit(Runnable action) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                action.run();
            }
        });
    }
}
