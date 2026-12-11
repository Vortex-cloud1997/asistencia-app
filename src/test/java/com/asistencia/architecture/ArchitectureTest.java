package com.asistencia.architecture;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * Reglas de la arquitectura (ver ARQUITECTURA.md). Es una prueba normal de JUnit, sin Quarkus: corre en
 * milisegundos y falla el build si alguien cruza una frontera.
 *
 * <pre>
 *   mode.tablet ─┐
 *                ├──▶ core ──▶ shared
 *   mode.desk  ──┘
 * </pre>
 */
@AnalyzeClasses(packages = "com.asistencia", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    // ---------- Zonas ----------

    @ArchTest
    static final ArchRule sharedEsIndependiente = noClasses()
            .that().resideInAPackage("com.asistencia.shared..")
            .should().dependOnClassesThat().resideInAnyPackage("com.asistencia.core..", "com.asistencia.mode..")
            .because("shared es genérico: no sabe nada de asistencia y se podría copiar a otro proyecto");

    @ArchTest
    static final ArchRule coreNoConoceLosModos = noClasses()
            .that().resideInAPackage("com.asistencia.core..")
            .should().dependOnClassesThat().resideInAPackage("com.asistencia.mode..")
            .because("el núcleo lo usan todos los modos; si conociera uno, no se podría entregar sin él");

    @ArchTest
    static final ArchRule tabletNoConoceDesk = noClasses()
            .that().resideInAPackage("com.asistencia.mode.tablet..")
            .should().dependOnClassesThat().resideInAPackage("com.asistencia.mode.desk..")
            .because("cada modo se puede quitar sin romper el otro");

    @ArchTest
    static final ArchRule deskNoConoceTablet = noClasses()
            .that().resideInAPackage("com.asistencia.mode.desk..")
            .should().dependOnClassesThat().resideInAPackage("com.asistencia.mode.tablet..")
            .because("cada modo se puede quitar sin romper el otro")
            .allowEmptyShould(true);   // mode.desk todavía no tiene clases

    // ---------- Capas hexagonales (en cada zona) ----------

    @ArchTest
    static final ArchRule dominioPuro = noClasses()
            .that().resideInAPackage("..domain..")
            .should().dependOnClassesThat().resideInAnyPackage("..application..", "..infrastructure..",
                    "jakarta..", "io.quarkus..", "io.vertx..", "org.hibernate..")
            .because("el dominio son las reglas del negocio en Java puro: sin frameworks ni base de datos");

    @ArchTest
    static final ArchRule aplicacionSinInfraestructura = noClasses()
            .that().resideInAPackage("..application..")
            .should().dependOnClassesThat().resideInAPackage("..infrastructure..")
            .because("los casos de uso hablan con puertos (interfaces); la infraestructura los implementa");
}
