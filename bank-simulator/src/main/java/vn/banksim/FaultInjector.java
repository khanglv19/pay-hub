package vn.banksim;

import java.util.concurrent.ThreadLocalRandom;

import org.springframework.stereotype.Component;

import vn.banksim.BankProperties.Faults;

@Component
class FaultInjector {

    private volatile Faults faults;

    FaultInjector(BankProperties properties) {
        this.faults = properties.faults();
    }

    Faults current() {
        return faults;
    }

    void change(Faults newFaults) {
        faults = newFaults;
    }

    static boolean happens(int percent) {
        return ThreadLocalRandom.current().nextInt(100) < percent;
    }
}
