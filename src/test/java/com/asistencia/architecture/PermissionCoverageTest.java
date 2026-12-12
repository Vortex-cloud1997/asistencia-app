package com.asistencia.architecture;

import com.asistencia.core.infrastructure.in.rest.AdminOnly;
import com.asistencia.core.infrastructure.in.rest.AnyAdminRole;
import com.asistencia.core.infrastructure.in.rest.RequiresPermission;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;

/**
 * Todo endpoint del panel declara qué permiso pide (o que lo puede usar cualquier rol). El filtro ya niega
 * los que no lo declaran; esta prueba avisa en el build, antes de que alguien lo descubra con un 403.
 */
@AnalyzeClasses(packages = "com.asistencia", importOptions = ImportOption.DoNotIncludeTests.class)
class PermissionCoverageTest {

    @ArchTest
    static final ArchRule endpointsDelPanelDeclaranSuPermiso = methods()
            .that().areAnnotatedWith(GET.class).or().areAnnotatedWith(POST.class)
            .or().areAnnotatedWith(PUT.class).or().areAnnotatedWith(DELETE.class)
            .should(declararPermisoSiSonDelPanel());

    private static ArchCondition<JavaMethod> declararPermisoSiSonDelPanel() {
        return new ArchCondition<>("declarar @RequiresPermission o @AnyAdminRole si son @AdminOnly") {
            @Override
            public void check(JavaMethod metodo, ConditionEvents eventos) {
                boolean delPanel = metodo.isAnnotatedWith(AdminOnly.class) || metodo.getOwner().isAnnotatedWith(AdminOnly.class);
                if (!delPanel) {
                    return;
                }
                boolean declara = metodo.isAnnotatedWith(RequiresPermission.class) || metodo.isAnnotatedWith(AnyAdminRole.class)
                        || metodo.getOwner().isAnnotatedWith(RequiresPermission.class)
                        || metodo.getOwner().isAnnotatedWith(AnyAdminRole.class);
                if (!declara) {
                    eventos.add(SimpleConditionEvent.violated(metodo,
                            metodo.getFullName() + " es del panel y no declara qué permiso pide"));
                }
            }
        };
    }
}
