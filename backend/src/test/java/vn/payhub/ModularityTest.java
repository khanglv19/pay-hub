package vn.payhub;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

class ModularityTest {

    @Test
    void modulesOnlyTalkThroughTheirPublicTypes() {
        ApplicationModules.of(PayHubApplication.class).verify();
    }
}
