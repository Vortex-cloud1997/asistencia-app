package com.asistencia.core.application.service;

import com.asistencia.core.application.AttendanceRules;
import com.asistencia.core.application.CompanyRulesProvider;
import com.asistencia.core.application.PrivacyNoticeProvider;
import com.asistencia.core.application.SessionRules;
import com.asistencia.core.application.port.in.RecordRemotePunchUseCase;
import com.asistencia.core.application.port.out.EmployeeRepository;
import com.asistencia.core.application.port.out.EmployeeSessionRepository;
import com.asistencia.core.application.port.out.OfficeSiteRepository;
import com.asistencia.core.application.port.out.PunchRepository;
import com.asistencia.core.application.port.out.RemoteWorkRepository;
import com.asistencia.core.application.port.out.SecretProtector;
import com.asistencia.core.domain.error.CoreError;
import com.asistencia.core.domain.model.CompanyRules;
import com.asistencia.core.domain.model.Employee;
import com.asistencia.core.domain.model.EmployeeSession.Channel;
import com.asistencia.core.domain.model.EmployeeSession;
import com.asistencia.core.domain.model.LastPunch;
import com.asistencia.core.domain.model.Punch;
import com.asistencia.core.domain.model.PunchLocation;
import com.asistencia.core.domain.model.PunchType;
import com.asistencia.core.domain.service.SiteLocator.Placement;
import com.asistencia.core.domain.service.SiteLocator;
import com.asistencia.shared.domain.error.DomainException;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

@ApplicationScoped
public class RecordRemotePunchService implements RecordRemotePunchUseCase {

    private final EmployeeSessionRepository sesiones;
    private final EmployeeRepository empleados;
    private final RemoteWorkRepository teletrabajo;
    private final OfficeSiteRepository sedes;
    private final PunchRepository marcaciones;
    private final SecretProtector secretos;
    private final AttendanceRules reglas;
    private final CompanyRulesProvider reglasEmpresa;
    private final SessionRules reglasSesion;
    private final PrivacyNoticeProvider avisosPrivacidad;
    private final Clock reloj;

    public RecordRemotePunchService(EmployeeSessionRepository sesiones, EmployeeRepository empleados,
                                    RemoteWorkRepository teletrabajo, OfficeSiteRepository sedes,
                                    PunchRepository marcaciones, SecretProtector secretos, AttendanceRules reglas,
                                    CompanyRulesProvider reglasEmpresa,
                                    SessionRules reglasSesion, PrivacyNoticeProvider avisosPrivacidad,
                                Clock reloj) {
        this.sesiones = sesiones;
        this.empleados = empleados;
        this.teletrabajo = teletrabajo;
        this.sedes = sedes;
        this.marcaciones = marcaciones;
        this.secretos = secretos;
        this.reglas = reglas;
        this.reglasEmpresa = reglasEmpresa;
        this.reglasSesion = reglasSesion;
        this.avisosPrivacidad = avisosPrivacidad;
        this.reloj = reloj;
    }

    @Override
    @Transactional
    public RemotePunchResult marcar(RemotePunchRequest solicitud) {
        Instant ahora = reloj.instant();
        if (solicitud.tokenSesion() == null || solicitud.tokenSesion().isBlank()) {
            throw new DomainException(CoreError.SESION_INVALIDA);
        }
        EmployeeSession sesion = sesiones.byTokenHash(secretos.huellaDeLlave(solicitud.tokenSesion()))
                .orElseThrow(() -> new DomainException(CoreError.SESION_INVALIDA));
        sesion.ensureChannel(Channel.MOBILE);
        sesion.ensureUsable(ahora, reglasSesion.inactividadDe(Channel.MOBILE));

        Employee empleado = empleados.porId(sesion.employeeId())
                .orElseThrow(() -> new DomainException(CoreError.EMPLEADO_INACTIVO));
        empleado.exigirActivo();
        empleado.exigirPinDefinitivo();
        if (empleado.marcaDesdeSuPc()) {
            throw new DomainException(CoreError.MARCA_DESDE_SU_PC);   // en casa, con el QR de su PC
        }
        if (!teletrabajo.enTeletrabajo(empleado.id(), reglas.diaDe(ahora))) {
            throw new DomainException(CoreError.SIN_TELETRABAJO_HOY);
        }
        avisosPrivacidad.exigirAceptado(empleado.companyId(), empleado.id());   // tocó «Entendido» del aviso vigente

        // Dónde estaba: si cae en una sede cuenta como esa sede (y si no es la suya, «otra sede»); lejos es
        // teletrabajo, no «fuera de zona». Sin ubicación queda «fuera de zona»: no se puede ver dónde estaba
        Placement lugar = SiteLocator.ubicar(sedes.deEmpresa(empleado.companyId()), empleado.siteId(),
                solicitud.latitud(), solicitud.longitud(), solicitud.precisionM());
        PunchLocation ubicacion = lugar.ubicacion().enTeletrabajo();

        // Bloqueo del empleado, intervalo mínimo y ENTRADA o SALIDA (como en los otros modos)
        empleados.porIdParaMarcar(empleado.id());
        Instant momento = reloj.instant();
        Optional<LastPunch> ultima = marcaciones.ultimaDe(empleado.id());
        CompanyRules reglasDeLaEmpresa = reglasEmpresa.de(empleado.companyId());
        ultima.ifPresent(u -> u.exigirIntervalo(momento, reglasDeLaEmpresa.intervaloMinimo()));
        PunchType tipo = ultima.map(u -> u.siguiente(momento, reglasDeLaEmpresa.duracionMaxima()))
                .orElse(PunchType.ENTRADA);

        marcaciones.guardar(Punch.desdeCasa(empleado.companyId(), empleado.id(), tipo, momento, solicitud.ip(),
                solicitud.foto(), ubicacion, lugar.siteId(), lugar.otraSede()));
        if (sesion.touch(ahora, reglasSesion.renovarCada())) {
            sesiones.save(sesion);
        }
        return new RemotePunchResult(empleado.nombre(), empleado.iniciales(), empleado.cargo(), tipo, momento,
                ubicacion.latitud() == null, ubicacion.distanciaM(), lugar.sede(), lugar.otraSede(),
                lugar.siteId() == null);
    }
}
