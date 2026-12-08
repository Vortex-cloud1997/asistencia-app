package com.asistencia.aplicacion.servicio;

import com.asistencia.aplicacion.ReglasSesion;
import com.asistencia.aplicacion.puerto.entrada.CurrentSessionUseCase;
import com.asistencia.aplicacion.puerto.salida.CompanyRepository;
import com.asistencia.aplicacion.puerto.salida.EmpleadoRepositorio;
import com.asistencia.aplicacion.puerto.salida.EmployeeSessionRepository;
import com.asistencia.aplicacion.puerto.salida.ProtectorDeSecretos;
import com.asistencia.dominio.excepcion.AsistenciaException;
import com.asistencia.dominio.excepcion.AsistenciaException.Motivo;
import com.asistencia.dominio.modelo.Company;
import com.asistencia.dominio.modelo.Empleado;
import com.asistencia.dominio.modelo.EmployeeSession;
import jakarta.enterprise.context.ApplicationScoped;

import java.time.Clock;

@ApplicationScoped
public class CurrentSessionService implements CurrentSessionUseCase {

    private final EmployeeSessionRepository sesiones;
    private final EmpleadoRepositorio empleados;
    private final CompanyRepository companies;
    private final ProtectorDeSecretos secretos;
    private final ReglasSesion reglas;
    private final Clock reloj;

    public CurrentSessionService(EmployeeSessionRepository sesiones, EmpleadoRepositorio empleados,
                                 CompanyRepository companies, ProtectorDeSecretos secretos,
                                 ReglasSesion reglas, Clock reloj) {
        this.sesiones = sesiones;
        this.empleados = empleados;
        this.companies = companies;
        this.secretos = secretos;
        this.reglas = reglas;
        this.reloj = reloj;
    }

    @Override
    public SessionProfile current(String tokenSesion) {
        if (tokenSesion == null || tokenSesion.isBlank()) {
            throw new AsistenciaException(Motivo.SESION_INVALIDA);
        }
        EmployeeSession sesion = sesiones.byTokenHash(secretos.huellaDeLlave(tokenSesion))
                .orElseThrow(() -> new AsistenciaException(Motivo.SESION_INVALIDA));
        sesion.ensureUsable(reloj.instant(), reglas.inactividad());

        Empleado empleado = empleados.porId(sesion.employeeId())
                .orElseThrow(() -> new AsistenciaException(Motivo.EMPLEADO_INACTIVO));
        empleado.exigirActivo();
        Company company = companies.byId(empleado.companyId())
                .orElseThrow(() -> new AsistenciaException(Motivo.SESION_INVALIDA));
        return new SessionProfile(empleado, CompanyBrandingService.toBranding(company));
    }
}
