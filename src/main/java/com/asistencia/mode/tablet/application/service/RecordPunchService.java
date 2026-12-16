package com.asistencia.mode.tablet.application.service;

import com.asistencia.core.application.CompanyRulesProvider;
import com.asistencia.core.application.SessionRules;
import com.asistencia.core.application.port.out.EmployeeRepository;
import com.asistencia.core.application.port.out.EmployeeSessionRepository;
import com.asistencia.core.application.port.out.PunchRepository;
import com.asistencia.core.application.port.out.QrTokenRepository;
import com.asistencia.core.application.port.out.SecretProtector;
import com.asistencia.core.domain.error.CoreError;
import com.asistencia.core.domain.model.CompanyRules;
import com.asistencia.core.domain.model.Employee;
import com.asistencia.core.domain.model.EmployeeSession.Channel;
import com.asistencia.core.domain.model.EmployeeSession;
import com.asistencia.core.domain.model.LastPunch;
import com.asistencia.core.domain.model.Punch;
import com.asistencia.core.domain.model.PunchType;
import com.asistencia.core.domain.model.QrToken;
import com.asistencia.mode.tablet.application.TabletRules;
import com.asistencia.mode.tablet.application.port.in.RecordPunchUseCase;
import com.asistencia.mode.tablet.application.port.out.DeviceRepository;
import com.asistencia.mode.tablet.domain.error.TabletError;
import com.asistencia.mode.tablet.domain.model.Device;
import com.asistencia.mode.tablet.domain.model.NetworkPolicy;
import com.asistencia.shared.domain.error.DomainException;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

@ApplicationScoped
public class RecordPunchService implements RecordPunchUseCase {

    private final QrTokenRepository tokens;
    private final DeviceRepository equipos;
    private final EmployeeRepository empleados;
    private final PunchRepository marcaciones;
    private final SecretProtector secretos;
    private final CompanyRulesProvider reglasEmpresa;
    private final TabletRules reglasTablet;
    private final EmployeeSessionRepository sesiones;
    private final SessionRules reglasSesion;
    private final Clock reloj;

    public RecordPunchService(QrTokenRepository tokens, DeviceRepository equipos,
                                    EmployeeRepository empleados, PunchRepository marcaciones,
                                    SecretProtector secretos, CompanyRulesProvider reglasEmpresa, TabletRules reglasTablet,
                                    EmployeeSessionRepository sesiones, SessionRules reglasSesion, Clock reloj) {
        this.tokens = tokens;
        this.equipos = equipos;
        this.empleados = empleados;
        this.marcaciones = marcaciones;
        this.secretos = secretos;
        this.reglasEmpresa = reglasEmpresa;
        this.reglasTablet = reglasTablet;
        this.sesiones = sesiones;
        this.reglasSesion = reglasSesion;
        this.reloj = reloj;
    }

    @Override
    @Transactional
    public PunchResult validar(PunchRequest solicitud) {
        Instant ahora = reloj.instant();

        Device equipo = equipos.porHuellaLlave(secretos.huellaDeLlave(solicitud.llaveEquipo()))
                .orElseThrow(() -> new DomainException(TabletError.EQUIPO_NO_AUTORIZADO));
        equipo.exigirActivo();

        QrToken token = tokens.porValorParaUsar(solicitud.token())
                .orElseThrow(() -> new DomainException(CoreError.TOKEN_NO_EXISTE));
        token.exigirEmpresa(equipo.companyId());
        token.usar(ahora);

        CompanyRules reglas = reglasEmpresa.de(equipo.companyId());
        if (reglas.validarRed() && !NetworkPolicy.mismaRed(token.ipOrigen(), solicitud.ipEquipo())) {
            throw new DomainException(TabletError.FUERA_DE_RED);
        }

        // El bloqueo serializa las marcaciones del empleado (evita dos ENTRADA seguidas).
        Employee empleado = empleados.porIdParaMarcar(token.empleadoId())
                .orElseThrow(() -> new DomainException(CoreError.TOKEN_NO_EXISTE));
        empleado.exigirActivo();
        // Un QR de una sesión cerrada, reemplazada o vencida ya no sirve. La tablet solo lee el QR del
        // celular: el de la PC (modo escritorio) lo escanea el celular registrado del mismo empleado.
        Optional<EmployeeSession> sesionDelToken = sesiones.byId(token.sessionId());
        if (sesionDelToken.map(EmployeeSession::channel).orElse(Channel.MOBILE) != Channel.MOBILE) {
            throw new DomainException(CoreError.TOKEN_NO_EXISTE);
        }
        boolean sesionVigente = sesionDelToken
                .map(sesion -> sesion.isUsable(ahora, reglasSesion.inactividadDe(sesion.channel())))
                .orElse(false);
        if (!sesionVigente) {
            throw new DomainException(CoreError.TOKEN_DE_SESION_CERRADA);
        }
        // Después del bloqueo, para que la hora respete el orden de procesamiento.
        Instant momento = reloj.instant();
        Optional<LastPunch> ultima = marcaciones.ultimaDe(empleado.id());

        ultima.ifPresent(u -> u.exigirIntervalo(momento, reglas.intervaloMinimo()));

        PunchType tipo = ultima.map(u -> u.siguiente(momento, reglas.duracionMaxima()))
                .orElse(PunchType.ENTRADA);

        // La validación también cuenta como latido.
        tokens.guardar(token);
        // La tablet de otra sede no rechaza: queda «otra sede» para que la administradora lo vea
        boolean otraSede = !equipo.siteId().equals(empleado.siteId());
        marcaciones.guardar(Punch.deTablet(equipo.companyId(), empleado.id(), equipo.id(), tipo,
                momento, solicitud.ipEquipo(), solicitud.foto(), equipo.siteId(), otraSede));
        equipo.registrarLatido(solicitud.ipEquipo(), momento);
        equipos.guardar(equipo);

        return new PunchResult(empleado.nombre(), empleado.iniciales(), empleado.cargo(), tipo, momento);
    }
}
