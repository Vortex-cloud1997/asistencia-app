package com.asistencia.mode.desk.application.service;

import com.asistencia.core.application.AttendanceRules;
import com.asistencia.core.application.SessionRules;
import com.asistencia.core.application.port.out.CompanyRepository;
import com.asistencia.core.application.port.out.EmployeeRepository;
import com.asistencia.core.application.port.out.EmployeeSessionRepository;
import com.asistencia.core.application.port.out.QrTokenRepository;
import com.asistencia.core.application.port.out.SecretProtector;
import com.asistencia.core.domain.error.CoreError;
import com.asistencia.core.domain.model.Employee;
import com.asistencia.core.domain.model.EmployeeSession.Channel;
import com.asistencia.core.domain.model.EmployeeSession;
import com.asistencia.core.domain.model.PunchMode;
import com.asistencia.core.domain.model.QrToken;
import com.asistencia.mode.desk.application.port.in.IssueDeskQrTokenUseCase;
import com.asistencia.mode.desk.domain.error.DeskError;
import com.asistencia.shared.domain.error.DomainException;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

import java.time.Clock;
import java.time.Instant;

@ApplicationScoped
public class IssueDeskQrTokenService implements IssueDeskQrTokenUseCase {

    private final QrTokenRepository tokens;
    private final EmployeeRepository empleados;
    private final CompanyRepository companies;
    private final EmployeeSessionRepository sesiones;
    private final SecretProtector secretos;
    private final AttendanceRules reglas;
    private final SessionRules reglasSesion;
    private final Clock reloj;

    public IssueDeskQrTokenService(QrTokenRepository tokens, EmployeeRepository empleados, CompanyRepository companies,
                                   EmployeeSessionRepository sesiones, SecretProtector secretos,
                                   AttendanceRules reglas, SessionRules reglasSesion, Clock reloj) {
        this.tokens = tokens;
        this.empleados = empleados;
        this.companies = companies;
        this.sesiones = sesiones;
        this.secretos = secretos;
        this.reglas = reglas;
        this.reglasSesion = reglasSesion;
        this.reloj = reloj;
    }

    @Override
    @Transactional
    public DeskQr generar(String tokenSesion, String ipOrigen) {
        Instant ahora = reloj.instant();
        if (tokenSesion == null || tokenSesion.isBlank()) {
            throw new DomainException(CoreError.SESION_INVALIDA);
        }
        EmployeeSession sesion = sesiones.byTokenHash(secretos.huellaDeLlave(tokenSesion))
                .orElseThrow(() -> new DomainException(CoreError.SESION_INVALIDA));
        sesion.ensureChannel(Channel.DESK);
        sesion.ensureUsable(ahora, reglasSesion.inactividadDe(Channel.DESK));

        Employee empleado = empleados.porId(sesion.employeeId())
                .orElseThrow(() -> new DomainException(CoreError.EMPLEADO_INACTIVO));
        empleado.exigirActivo();
        empleado.exigirPinDefinitivo();
        boolean enEscritorio = companies.byId(empleado.companyId())
                .map(company -> company.punchMode() == PunchMode.DESK)
                .orElse(false);
        if (!enEscritorio) {
            throw new DomainException(DeskError.EMPRESA_EN_MODO_TABLET);
        }

        // Pedir el QR es la actividad que mantiene viva la sesión de la PC
        if (sesion.touch(ahora, reglasSesion.renovarCada())) {
            sesiones.save(sesion);
        }
        QrToken token = QrToken.emitir(empleado.id(), empleado.companyId(), sesion.id(), ipOrigen, ahora,
                reglas.vigenciaToken());
        tokens.guardar(token);
        return new DeskQr(token.valor(), token.expiraEn(), reglas.renovacionQr().toSeconds());
    }
}
