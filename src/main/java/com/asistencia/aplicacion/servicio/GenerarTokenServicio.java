package com.asistencia.aplicacion.servicio;

import com.asistencia.aplicacion.ReglasAsistencia;
import com.asistencia.aplicacion.ReglasSesion;
import com.asistencia.aplicacion.puerto.entrada.GenerarTokenCasoDeUso;
import com.asistencia.aplicacion.puerto.salida.EmpleadoRepositorio;
import com.asistencia.aplicacion.puerto.salida.EmployeeSessionRepository;
import com.asistencia.aplicacion.puerto.salida.EquipoRepositorio;
import com.asistencia.aplicacion.puerto.salida.ProtectorDeSecretos;
import com.asistencia.aplicacion.puerto.salida.TokenRepositorio;
import com.asistencia.dominio.excepcion.AsistenciaException;
import com.asistencia.dominio.excepcion.AsistenciaException.Motivo;
import com.asistencia.dominio.modelo.Empleado;
import com.asistencia.dominio.modelo.EmployeeSession;
import com.asistencia.dominio.modelo.Equipo;
import com.asistencia.dominio.modelo.PoliticaDeRed;
import com.asistencia.dominio.modelo.TokenQr;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

@ApplicationScoped
public class GenerarTokenServicio implements GenerarTokenCasoDeUso {

    private final TokenRepositorio tokens;
    private final EmpleadoRepositorio empleados;
    private final EquipoRepositorio equipos;
    private final EmployeeSessionRepository sesiones;
    private final ProtectorDeSecretos secretos;
    private final ReglasAsistencia reglas;
    private final ReglasSesion reglasSesion;
    private final Clock reloj;

    public GenerarTokenServicio(TokenRepositorio tokens, EmpleadoRepositorio empleados, EquipoRepositorio equipos,
                                EmployeeSessionRepository sesiones, ProtectorDeSecretos secretos,
                                ReglasAsistencia reglas, ReglasSesion reglasSesion, Clock reloj) {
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
    public TokenEmitido generar(String tokenSesion, String ipOrigen) {
        Instant ahora = reloj.instant();

        if (tokenSesion == null || tokenSesion.isBlank()) {
            throw new AsistenciaException(Motivo.SESION_INVALIDA);
        }
        EmployeeSession sesion = sesiones.byTokenHash(secretos.huellaDeLlave(tokenSesion))
                .orElseThrow(() -> new AsistenciaException(Motivo.SESION_INVALIDA));
        sesion.ensureUsable(ahora, reglasSesion.inactividad());

        // Sin bloqueo: se llama cada pocos segundos y no debe frenar las marcaciones.
        Empleado empleado = empleados.porId(sesion.employeeId())
                .orElseThrow(() -> new AsistenciaException(Motivo.EMPLEADO_INACTIVO));
        empleado.exigirActivo();

        // Pedir el QR es la actividad que mantiene viva la sesión.
        if (sesion.touch(ahora, reglasSesion.renovarCada())) {
            sesiones.save(sesion);
        }

        EstadoRed estado = estadoDeRed(empleado.companyId(), ipOrigen, ahora);

        if (estado == EstadoRed.FUERA_DE_RED) {
            return new TokenEmitido(null, null, estado, reglas.renovacionFueraDeRed().toSeconds());
        }
        TokenQr token = TokenQr.emitir(empleado.id(), empleado.companyId(), sesion.id(), ipOrigen, ahora, reglas.vigenciaToken());
        tokens.guardar(token);
        return new TokenEmitido(token.valor(), token.expiraEn(), estado, reglas.renovacionQr().toSeconds());
    }

    /** Solo cuentan los equipos de la misma empresa. */
    private EstadoRed estadoDeRed(Long companyId, String ipOrigen, Instant ahora) {
        if (!reglas.validarRed()) {
            return EstadoRed.EN_RED;   // modo demo
        }
        List<Equipo> conLatido = equipos.conLatidoDesde(companyId, ahora.minus(reglas.ventanaLatido()));
        if (conLatido.isEmpty()) {
            return EstadoRed.SIN_REFERENCIA;
        }
        boolean coincide = conLatido.stream()
                .anyMatch(equipo -> PoliticaDeRed.mismaRed(equipo.ultimaIp(), ipOrigen));
        return coincide ? EstadoRed.EN_RED : EstadoRed.FUERA_DE_RED;
    }
}
