package com.asistencia.application.service;

import com.asistencia.application.AttendanceRules;
import com.asistencia.application.SessionRules;
import com.asistencia.application.port.in.IssueQrTokenUseCase;
import com.asistencia.application.port.out.EmployeeRepository;
import com.asistencia.application.port.out.EmployeeSessionRepository;
import com.asistencia.application.port.out.DeviceRepository;
import com.asistencia.application.port.out.SecretProtector;
import com.asistencia.application.port.out.QrTokenRepository;
import com.asistencia.domain.exception.AttendanceException;
import com.asistencia.domain.exception.AttendanceException.Reason;
import com.asistencia.domain.model.Employee;
import com.asistencia.domain.model.EmployeeSession;
import com.asistencia.domain.model.Device;
import com.asistencia.domain.model.NetworkPolicy;
import com.asistencia.domain.model.QrToken;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

@ApplicationScoped
public class IssueQrTokenService implements IssueQrTokenUseCase {

    private final QrTokenRepository tokens;
    private final EmployeeRepository empleados;
    private final DeviceRepository equipos;
    private final EmployeeSessionRepository sesiones;
    private final SecretProtector secretos;
    private final AttendanceRules reglas;
    private final SessionRules reglasSesion;
    private final Clock reloj;

    public IssueQrTokenService(QrTokenRepository tokens, EmployeeRepository empleados, DeviceRepository equipos,
                                EmployeeSessionRepository sesiones, SecretProtector secretos,
                                AttendanceRules reglas, SessionRules reglasSesion, Clock reloj) {
        this.tokens = tokens;
        this.empleados = empleados;
        this.equipos = equipos;
        this.sesiones = sesiones;
        this.secretos = secretos;
        this.reglas = reglas;
        this.reglasSesion = reglasSesion;
        this.reloj = reloj;
    }

    @Override
    @Transactional
    public IssuedToken generar(String tokenSesion, String ipOrigen) {
        Instant ahora = reloj.instant();

        if (tokenSesion == null || tokenSesion.isBlank()) {
            throw new AttendanceException(Reason.SESION_INVALIDA);
        }
        EmployeeSession sesion = sesiones.byTokenHash(secretos.huellaDeLlave(tokenSesion))
                .orElseThrow(() -> new AttendanceException(Reason.SESION_INVALIDA));
        sesion.ensureUsable(ahora, reglasSesion.inactividad());

        // Sin bloqueo: se llama cada pocos segundos y no debe frenar las marcaciones.
        Employee empleado = empleados.porId(sesion.employeeId())
                .orElseThrow(() -> new AttendanceException(Reason.EMPLEADO_INACTIVO));
        empleado.exigirActivo();
        empleado.exigirPinDefinitivo();

        // Pedir el QR es la actividad que mantiene viva la sesión.
        if (sesion.touch(ahora, reglasSesion.renovarCada())) {
            sesiones.save(sesion);
        }

        NetworkStatus estado = estadoDeRed(empleado.companyId(), ipOrigen, ahora);

        if (estado == NetworkStatus.FUERA_DE_RED) {
            return new IssuedToken(null, null, estado, reglas.renovacionFueraDeRed().toSeconds());
        }
        QrToken token = QrToken.emitir(empleado.id(), empleado.companyId(), sesion.id(), ipOrigen, ahora, reglas.vigenciaToken());
        tokens.guardar(token);
        return new IssuedToken(token.valor(), token.expiraEn(), estado, reglas.renovacionQr().toSeconds());
    }

    /** Solo cuentan los equipos de la misma empresa. */
    private NetworkStatus estadoDeRed(Long companyId, String ipOrigen, Instant ahora) {
        if (!reglas.validarRed()) {
            return NetworkStatus.EN_RED;   // modo demo
        }
        List<Device> conLatido = equipos.conLatidoDesde(companyId, ahora.minus(reglas.ventanaLatido()));
        if (conLatido.isEmpty()) {
            return NetworkStatus.SIN_REFERENCIA;
        }
        boolean coincide = conLatido.stream()
                .anyMatch(equipo -> NetworkPolicy.mismaRed(equipo.ultimaIp(), ipOrigen));
        return coincide ? NetworkStatus.EN_RED : NetworkStatus.FUERA_DE_RED;
    }
}
