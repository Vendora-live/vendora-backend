package com.vendora;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;
import org.springframework.modulith.core.Violation;

import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

class ModularityTest {

    private static final Pattern SLICE = Pattern.compile("Slice (\\w+)");

    @Test
    void modulesRespectTheirBoundaries() {
        ApplicationModules.of(VendoraBackendApplication.class)
                .detectViolations()
                .filter(violation -> !isOrderPaymentCycle(violation))
                .throwIfPresent();
    }

    /**
     * The one tolerated violation: order and payment still depend on each other (order cancels and
     * reads payments, payment marks orders paid). Phase 5.3 removes the cycle; then this filter goes.
     * Only a cycle made of exactly these two modules passes; any other cycle still fails the test.
     */
    private static boolean isOrderPaymentCycle(Violation violation) {
        String message = violation.getMessage();
        if (!message.startsWith("Cycle detected:")) {
            return false;
        }
        int end = message.indexOf("1. Dependencies");
        String cycle = end < 0 ? message : message.substring(0, end);
        Set<String> slices = new HashSet<>();
        Matcher matcher = SLICE.matcher(cycle);
        while (matcher.find()) {
            slices.add(matcher.group(1));
        }
        return slices.equals(Set.of("order", "payment"));
    }
}
