package com.asistencia.aplicacion.servicio;

import com.asistencia.aplicacion.ReglasSesion;
import com.asistencia.aplicacion.puerto.entrada.IniciarSesionCasoDeUso;
import com.asistencia.aplicacion.puerto.salida.CompanyRepository;
import com.asistencia.aplicacion.puerto.salida.EmpleadoRepositorio;
import com.asistencia.aplicacion.puerto.salida.EmployeeSessionRepository;
import com.asistencia.aplicacion.puerto.salida.LoginFailureRepository;
import com.asistencia.aplicacion.puerto.salida.ProtectorDeSecretos;
import com.asistencia.dominio.excepcion.AsistenciaException;
import com.asistencia.dominio.excepcion.AsistenciaException.Motivo;
import com.asistencia.dominio.modelo.Company;
import com.asistencia.dominio.modelo.Empleado;
import com.asistencia.dominio.modelo.EmployeeSession;
import com.asistencia.dominio.modelo.EmployeeSession.RevokeReason;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

@ApplicationScoped
public class IniciarSesionServicio implements IniciarSesionCasoDeUso {

    private final CompanyRepository companies;
    private final EmpleadoRepositorio empleados;
    private final EmployeeSessionRepository sesiones;
    private final LoginFailureRepository fallos;
    private final ProtectorDeSecretos secretos;
    private final ReglasSesion reglas;
    private final Clock reloj;

    public IniciarSesionServicio(CompanyRepository companies, EmpleadoRepositorio empleados,
                                 EmployeeSessionRepository sesiones, LoginFailureRepository fallos,
                                 ProtectorDeSecretos secretos, ReglasSesion reglas, Clock reloj) {
        this.companies = companies;
        this.empleados = empleados;
        this.sesiones = sesiones;
        this.fallos = fallos;
        this.secretos = secretos;
        this.reglas = reglas;
        this.reloj = reloj;
    }

    @Override
    @Transactional(dontRollbackOn = AsistenciaException.class)   // el intento fallido debe quedar registrado
    public SesionIniciada iniciar(String empresa, String codigo, String pin, String ip) {
        Instant ahora = reloj.instant();
        Instant desde = ahora.minus(reglas.ventanaIntentos());
        if (fallos.countForAccountSince(empresa, codigo, desde) >= reglas.maxFallosCuenta()
                || fallos.countForIpSince(ip, desde) >= reglas.maxFallosIp()) {
            throw new AsistenciaException(Motivo.DEMASIADOS_INTENTOS);
        }

        // Mismo error en todos los casos para no revelar qué empresas o códigos existen.
        Optional<Empleado> valido = companies.byCode(empresa)
                .filter(Company::active)
                .flatMap(company -> empleados.porCodigo(company.id(), codigo))
                .filter(Empleado::activo)
                .filter(empleado -> secretos.pinCoincide(pin, empleado.pinHash()));
        if (valido.isEmpty()) {
            fallos.record(empresa, codigo, ip, ahora);
            throw new AsistenciaException(Motivo.CREDENCIALES_INVALIDAS);
        }
        Empleado empleado = valido.get();

        // Mismo bloqueo que al marcar: logins simultáneos del empleado se procesan uno por uno.
        empleados.porIdParaMarcar(empleado.id());
        sesiones.revokeActive(empleado.id(), ahora, RevokeReason.REPLACED);

        String token = secretos.nuevoSecretoAleatorio();
        sesiones.save(EmployeeSession.open(empleado.companyId(), empleado.id(), secretos.huellaDeLlave(token), ahora));
        return new SesionIniciada(empleado, token);
    }
}
