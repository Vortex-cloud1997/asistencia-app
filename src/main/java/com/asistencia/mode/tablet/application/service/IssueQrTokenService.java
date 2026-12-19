package com.asistencia.mode.tablet.application.service;

import com.asistencia.core.application.AttendanceRules;
import com.asistencia.core.application.CompanyRulesProvider;
import com.asistencia.core.application.PrivacyNoticeProvider;
import com.asistencia.core.application.SessionRules;
import com.asistencia.core.application.port.out.EmployeeRepository;
import com.asistencia.core.application.port.out.EmployeeSessionRepository;
import com.asistencia.core.application.port.out.QrTokenRepository;
import com.asistencia.core.application.port.out.SecretProtector;
import com.asistencia.core.domain.error.CoreError;
import com.asistencia.core.domain.model.Employee;
import com.asistencia.core.domain.model.EmployeeSession.Channel;
import com.asistencia.core.domain.model.EmployeeSession;
import com.asistencia.core.domain.model.QrToken;
import com.asistencia.mode.tablet.application.TabletRules;
import com.asistencia.mode.tablet.application.port.in.IssueQrTokenUseCase;
import com.asistencia.mode.tablet.application.port.out.DeviceRepository;
import com.asistencia.mode.tablet.domain.model.Device;
import com.asistencia.mode.tablet.domain.model.NetworkPolicy;
import com.asistencia.shared.domain.error.DomainException;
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
    private final TabletRules reglasTablet;
    private final CompanyRulesProvider reglasEmpresa;
    private final SessionRules reglasSesion;
    private final PrivacyNoticeProvider avisosPrivacidad;
    private final Clock reloj;

    public IssueQrTokenService(QrTokenRepository tokens, EmployeeRepository empleados, DeviceRepository equipos,
                                EmployeeSessionRepository sesiones, SecretProtector secretos,
                                AttendanceRules reglas, TabletRules reglasTablet, CompanyRulesProvider reglasEmpresa,
                                SessionRules reglasSesion, PrivacyNoticeProvider avisosPrivacidad,
                                Clock reloj) {
        this.tokens = tokens;
        this.empleados = empleados;
        this.equipos = equipos;
        this.sesiones = sesiones;
        this.secretos = secretos;
        this.reglas = reglas;
        this.reglasTablet = reglasTablet;
        this.reglasEmpresa = reglasEmpresa;
        this.reglasSesion = reglasSesion;
        this.avisosPrivacidad = avisosPrivacidad;
        this.reloj = reloj;
    }

    @Override
    @Transactional
    public IssuedToken generar(String tokenSesion, String ipOrigen) {
        Instant ahora = reloj.instant();

        if (tokenSesion == null || tokenSesion.isBlank()) {
            throw new DomainException(CoreError.SESION_INVALIDA);
        }
        EmployeeSession sesion = sesiones.byTokenHash(secretos.huellaDeLlave(tokenSesion))
                .orElseThrow(() -> new DomainException(CoreError.SESION_INVALIDA));
        sesion.ensureChannel(Channel.MOBILE);   // el QR del modo tablet lo pide el celular
        sesion.ensureUsable(ahora, reglasSesion.inactividadDe(Channel.MOBILE));

        // Sin bloqueo: se llama cada pocos segundos y no debe frenar las marcaciones.
        Employee empleado = empleados.porId(sesion.employeeId())
                .orElseThrow(() -> new DomainException(CoreError.EMPLEADO_INACTIVO));
        empleado.exigirActivo();
        empleado.exigirPinDefinitivo();
        if (empleado.marcaDesdeSuPc()) {
            throw new DomainException(CoreError.MARCA_DESDE_SU_PC);   // una sola forma de marcar por empleado
        }
        // Sin «Entendido» del aviso de privacidad vigente, no hay QR (va después de la forma de marcar: así un
        // error de forma dice lo que es)
        avisosPrivacidad.exigirAceptado(empleado.companyId(), empleado.id());

        // Pedir el QR es la actividad que mantiene viva la sesión.
        if (sesion.touch(ahora, reglasSesion.renovarCada())) {
            sesiones.save(sesion);
        }

        NetworkStatus estado = estadoDeRed(empleado.companyId(), ipOrigen, ahora);

        if (estado == NetworkStatus.FUERA_DE_RED) {
            return new IssuedToken(null, null, estado, reglasTablet.renovacionFueraDeRed().toSeconds());
        }
        QrToken token = QrToken.emitir(empleado.id(), empleado.companyId(), sesion.id(), ipOrigen, ahora, reglas.vigenciaToken());
        tokens.guardar(token);
        return new IssuedToken(token.valor(), token.expiraEn(), estado, reglas.renovacionQr().toSeconds());
    }

    /** Solo cuentan los equipos de la misma empresa. */
    private NetworkStatus estadoDeRed(Long companyId, String ipOrigen, Instant ahora) {
        if (!reglasEmpresa.de(companyId).validarRed()) {
            return NetworkStatus.EN_RED;   // la empresa no valida la red (modo demo)
        }
        List<Device> conLatido = equipos.conLatidoDesde(companyId, ahora.minus(reglasTablet.ventanaLatido()));
        if (conLatido.isEmpty()) {
            return NetworkStatus.SIN_REFERENCIA;
        }
        boolean coincide = conLatido.stream()
                .anyMatch(equipo -> NetworkPolicy.mismaRed(equipo.ultimaIp(), ipOrigen));
        return coincide ? NetworkStatus.EN_RED : NetworkStatus.FUERA_DE_RED;
    }
}
