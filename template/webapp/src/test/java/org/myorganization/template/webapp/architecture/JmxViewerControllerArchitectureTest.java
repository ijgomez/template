package org.myorganization.template.webapp.architecture;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noMethods;

/**
 * The JMX viewer is read-only: its controller must only declare GET handlers.
 * <p>
 * <b>Validates: Requirements 2.2, 2.3</b>
 */
@AnalyzeClasses(packages = "org.myorganization.template.webapp.controller",
        importOptions = ImportOption.DoNotIncludeTests.class)
class JmxViewerControllerArchitectureTest {

    @ArchTest
    static final ArchRule jmx_controller_declares_no_write_mappings = noMethods()
            .that().areDeclaredInClassesThat().haveSimpleNameStartingWith("JmxViewerController")
            .should().beAnnotatedWith(PostMapping.class)
            .orShould().beAnnotatedWith(PutMapping.class)
            .orShould().beAnnotatedWith(PatchMapping.class)
            .orShould().beAnnotatedWith(DeleteMapping.class)
            .orShould().beAnnotatedWith(RequestMapping.class);
}
