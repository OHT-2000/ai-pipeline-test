package com.marketplace.platform;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.library.dependencies.SlicesRuleDefinition;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * NFR-005/NFR-006: the domain layer stays framework-free and the module graph has no cycles.
 * Written as plain JUnit tests so the rules run inside the tagged feature gate; the ArchUnit JUnit
 * engine silently skipped them under {@code -Dgroups}.
 */
@Tag("feature-001")
class ArchitectureTest {

    private static final JavaClasses CLASSES = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("com.marketplace");

    @Test
    @DisplayName("NFR-005: domain packages do not depend on Spring, JPA or Servlet APIs")
    void domainDoesNotDependOnFrameworks() {
        noClasses()
                .that().resideInAPackage("..domain..")
                .should().dependOnClassesThat()
                .resideInAnyPackage("org.springframework..", "jakarta.persistence..", "jakarta.servlet..")
                .allowEmptyShould(true) // no domain package exists until FEAT-003; rule arms itself then
                .check(CLASSES);
    }

    @Test
    @DisplayName("NFR-006: module packages contain no dependency cycles")
    void noPackageCycles() {
        SlicesRuleDefinition.slices()
                .matching("com.marketplace.(*)..")
                .should().beFreeOfCycles()
                .check(CLASSES);
    }
}
