package com.asistencia.core.application.port.in;

import com.asistencia.core.application.port.in.CompanyBrandingUseCase.CompanyBranding;
import com.asistencia.core.domain.model.Administrator.Role;
import com.asistencia.core.domain.model.AuditEntry.Actor;

/** Acceso de la administradora al panel. */
public interface AdminAccessUseCase {

    /** Usa el enlace de un solo uso y define la contraseña. Cierra las sesiones abiertas. */
    void activar(String tokenEnlace, String contrasena);

    /** Devuelve el valor de la cookie; en la base solo queda su hash. */
    String ingresar(String correo, String contrasena, String ip);

    void salir(String tokenSesion);

    /** Valida la sesión y registra actividad. */
    CurrentAdministrator actual(String tokenSesion);

    record CurrentAdministrator(Long id, Long companyId, String nombre, String correo, Role rol,
                                CompanyBranding empresa) {

        /** Cómo firma en la bitácora. */
        public Actor comoActor() {
            return Actor.administradora(id, nombre);
        }
    }
}
