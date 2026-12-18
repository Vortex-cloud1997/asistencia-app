package com.asistencia.architecture;

import com.asistencia.core.infrastructure.in.rest.AdminOnly;
import com.asistencia.core.infrastructure.in.rest.Audited;
import com.asistencia.core.infrastructure.in.rest.NotAudited;
import com.asistencia.core.infrastructure.in.rest.OperatorOnly;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;

/**
 * Todo endpoint de escritura del panel o del operador declara si queda en la bitácora ({@link Audited}) o por qué
 * no ({@link NotAudited}). Así, una acción nueva no puede quedar sin auditar por olvido: falla el build.
 */
@AnalyzeClasses(packages = "com.asistencia", importOptions = ImportOption.DoNotIncludeTests.class)
class AuditCoverageTest {

    @ArchTest
    static final ArchRule escriturasDelPanelYDelOperadorSeAuditan = methods()
            .that().areAnnotatedWith(POST.class).or().areAnnotatedWith(PUT.class).or().areAnnotatedWith(DELETE.class)
            .should(declararSiSeAuditanCuandoSonDelPanelODelOperador());

    private static ArchCondition<JavaMethod> declararSiSeAuditanCuandoSonDelPanelODelOperador() {
        return new ArchCondition<>("declarar @Audited o @NotAudited si son @AdminOnly u @OperatorOnly") {
            @Override
            public void check(JavaMethod metodo, ConditionEvents eventos) {
                boolean protegido = metodo.isAnnotatedWith(AdminOnly.class) || metodo.getOwner().isAnnotatedWith(AdminOnly.class)
                        || metodo.isAnnotatedWith(OperatorOnly.class) || metodo.getOwner().isAnnotatedWith(OperatorOnly.class);
                if (!protegido) {
                    return;
                }
                boolean auditado = metodo.isAnnotatedWith(Audited.class);
                boolean excluido = metodo.isAnnotatedWith(NotAudited.class);
                if (auditado == excluido) {   // ninguna de las dos, o las dos a la vez
                    eventos.add(SimpleConditionEvent.violated(metodo, metodo.getFullName()
                            + " escribe en el panel o como operador y debe declarar @Audited o @NotAudited (solo una)"));
                }
            }
        };
    }
}
