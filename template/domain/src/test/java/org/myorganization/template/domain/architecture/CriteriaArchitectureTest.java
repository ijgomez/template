package org.myorganization.template.domain.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import org.myorganization.template.domain.criteria.AbstractCriteria;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/**
 * Architecture rules for the search criteria classes and the Spring boundary of the domain module.
 */
@AnalyzeClasses(packages = "org.myorganization.template.domain", importOptions = ImportOption.DoNotIncludeTests.class)
class CriteriaArchitectureTest {

    @ArchTest
    static final ArchRule criteria_should_extend_abstract_criteria = classes()
            .that().haveSimpleNameEndingWith("Criteria")
            .and().doNotHaveSimpleName("AbstractCriteria")
            .should().beAssignableTo(AbstractCriteria.class)
            .allowEmptyShould(false);

    @ArchTest
    static final ArchRule criteria_should_reside_in_criteria_package = classes()
            .that().areAssignableTo(AbstractCriteria.class)
            .should().resideInAPackage("..domain.criteria..");

    @ArchTest
    static final ArchRule criteria_should_have_criteria_suffix = classes()
            .that().areAssignableTo(AbstractCriteria.class)
            .should().haveSimpleNameEndingWith("Criteria");

    @ArchTest
    static final ArchRule domain_should_not_depend_on_spring_except_abstract_criteria = noClasses()
            .that().resideInAPackage("..domain..")
            .and().doNotHaveFullyQualifiedName(AbstractCriteria.class.getName())
            .should().dependOnClassesThat()
            .resideInAnyPackage("org.springframework..")
            .because("domain is pure Java; the only Spring type allowed is Pageable, inside AbstractCriteria");
}
