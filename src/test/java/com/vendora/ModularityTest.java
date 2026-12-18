package com.vendora;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

class ModularityTest {

    @Test
    void modulesRespectTheirBoundaries() {
        ApplicationModules.of(VendoraBackendApplication.class)
                .detectViolations()
                .throwIfPresent();
    }
}
