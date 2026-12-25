package com.vendora.payment.internal.stripe;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.Test;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/** The Stripe SDK is a detail of one adapter; orders and refunds must not know it. */
class StripeIsolationTest {

    @Test
    void only_the_stripe_adapter_uses_the_stripe_sdk() {
        JavaClasses production = new ClassFileImporter()
                .withImportOption(new ImportOption.DoNotIncludeTests())
                .importPackages("com.vendora");

        noClasses().that().resideOutsideOfPackage("com.vendora.payment.internal.stripe..")
                .should().dependOnClassesThat().resideInAPackage("com.stripe..")
                .check(production);
    }
}
