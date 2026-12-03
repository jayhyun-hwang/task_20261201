package com.task.group

import com.tngtech.archunit.core.importer.ClassFileImporter
import com.tngtech.archunit.core.importer.ImportOption
import com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses
import com.tngtech.archunit.library.Architectures.layeredArchitecture
import org.junit.jupiter.api.Test

/** 계층 의존 방향(api → application → domain, infrastructure → application/domain)을 검증한다. */
class ArchitectureTest {

    private val classes = ClassFileImporter()
        .withImportOption(ImportOption.DoNotIncludeTests())
        .importPackages("com.task.group")

    @Test
    fun `계층 간 의존 방향을 지킨다`() {
        layeredArchitecture()
            .consideringOnlyDependenciesInLayers()
            .layer("Api").definedBy("com.task.group.api..")
            .layer("Application").definedBy("com.task.group.application..")
            .layer("Domain").definedBy("com.task.group.domain..")
            .layer("Infrastructure").definedBy("com.task.group.infrastructure..")
            .whereLayer("Api").mayNotBeAccessedByAnyLayer()
            .whereLayer("Infrastructure").mayNotBeAccessedByAnyLayer()
            .whereLayer("Application").mayOnlyBeAccessedByLayers("Api", "Infrastructure")
            .whereLayer("Domain").mayOnlyBeAccessedByLayers("Api", "Application", "Infrastructure")
            .check(classes)
    }

    @Test
    fun `domain 은 프레임워크에 의존하지 않는다`() {
        noClasses().that().resideInAPackage("com.task.group.domain..")
            .should().dependOnClassesThat().resideInAnyPackage("org.springframework..", "jakarta..")
            .check(classes)
    }
}
