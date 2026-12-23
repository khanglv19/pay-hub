package vn.payhub.payment.internal;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import vn.payhub.identity.UserActivated;
import vn.payhub.ledger.Ledger;

/** Chạy ngay trong transaction kích hoạt: không bao giờ có tài khoản hoạt động mà thiếu ví. */
@Component
class OpenWalletOnActivation {

    private final Ledger ledger;

    OpenWalletOnActivation(Ledger ledger) {
        this.ledger = ledger;
    }

    @EventListener
    void on(UserActivated event) {
        ledger.openWallet(event.userId());
    }
}
