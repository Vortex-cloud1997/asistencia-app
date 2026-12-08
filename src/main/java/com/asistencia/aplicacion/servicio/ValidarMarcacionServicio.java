package com.asistencia.aplicacion.servicio;

import com.asistencia.aplicacion.ReglasAsistencia;
import com.asistencia.aplicacion.ReglasSesion;
import com.asistencia.aplicacion.puerto.entrada.ValidarMarcacionCasoDeUso;
import com.asistencia.aplicacion.puerto.salida.EmpleadoRepositorio;
import com.asistencia.aplicacion.puerto.salida.EmployeeSessionRepository;
import com.asistencia.aplicacion.puerto.salida.EquipoRepositorio;
import com.asistencia.aplicacion.puerto.salida.MarcacionRepositorio;
import com.asistencia.aplicacion.puerto.salida.ProtectorDeSecretos;
import com.asistencia.aplicacion.puerto.salida.TokenRepositorio;
import com.asistencia.dominio.excepcion.AsistenciaException;
import com.asistencia.dominio.excepcion.AsistenciaException.Motivo;
import com.asistencia.dominio.modelo.Empleado;
import com.asistencia.dominio.modelo.Equipo;
import com.asistencia.dominio.modelo.Marcacion;
import com.asistencia.dominio.modelo.PoliticaDeRed;
import com.asistencia.dominio.modelo.TipoMarcacion;
import com.asistencia.dominio.modelo.TokenQr;
import com.asistencia.dominio.modelo.UltimaMarcacion;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;

@ApplicationScoped
public class ValidarMarcacionServicio implements ValidarMarcacionCasoDeUso {

    private final TokenRepositorio tokens;
    private final EquipoRepositorio equipos;
    private final EmpleadoRepositorio empleados;
    private final MarcacionRepositorio marcaciones;
    private final ProtectorDeSecretos secretos;
    private final ReglasAsistencia reglas;
    private final EmployeeSessionRepository sesiones;
    private final ReglasSesion reglasSesion;
    private final Clock reloj;

    public ValidarMarcacionServicio(TokenRepositorio tokens, EquipoRepositorio equipos,
                                    EmpleadoRepositorio empleados, MarcacionRepositorio marcaciones,
                                    ProtectorDeSecretos secretos, ReglasAsistencia reglas,
                                    EmployeeSessionRepository sesiones, ReglasSesion reglasSesion, Clock reloj) {
        this.tokens = tokens;
        this.equipos = equipos;
        this.empleados = empleados;
        this.marcaciones = marcaciones;
        this.secretos = secretos;
        this.reglas = reglas;
        this.sesiones = sesiones;
        this.reglasSesion = reglasSesion;
        this.reloj = reloj;
    }

    @Override
    @Transactional
    public ResultadoMarcacion validar(SolicitudMarcacion solicitud) {
        Instant ahora = reloj.instant();

        Equipo equipo = equipos.porHuellaLlave(secretos.huellaDeLlave(solicitud.llaveEquipo()))
                .orElseThrow(() -> new AsistenciaException(Motivo.EQUIPO_NO_AUTORIZADO));

        TokenQr token = tokens.porValorParaUsar(solicitud.token())
                .orElseThrow(() -> new AsistenciaException(Motivo.TOKEN_NO_EXISTE));
        token.exigirEmpresa(equipo.companyId());
        token.usar(ahora);

        if (reglas.validarRed() && !PoliticaDeRed.mismaRed(token.ipOrigen(), solicitud.ipEquipo())) {
            throw new AsistenciaException(Motivo.FUERA_DE_RED);
        }

        // El bloqueo serializa las marcaciones del empleado (evita dos ENTRADA seguidas).
        Empleado empleado = empleados.porIdParaMarcar(token.empleadoId())
                .orElseThrow(() -> new AsistenciaException(Motivo.TOKEN_NO_EXISTE));
        empleado.exigirActivo();
        // Un QR de una sesión cerrada, reemplazada o vencida ya no sirve.
        boolean sesionVigente = sesiones.byId(token.sessionId())
                .map(sesion -> sesion.isUsable(ahora, reglasSesion.inactividad()))
                .orElse(false);
        if (!sesionVigente) {
            throw new AsistenciaException(Motivo.TOKEN_DE_SESION_CERRADA);
        }
        // Después del bloqueo, para que la hora respete el orden de procesamiento.
        Instant momento = reloj.instant();
        Optional<UltimaMarcacion> ultima = marcaciones.ultimaDe(empleado.id());

        ultima.ifPresent(u -> u.exigirIntervalo(momento, reglas.intervaloMinimoMarcacion()));

        // La alternancia ENTRADA/SALIDA se reinicia cada día.
        LocalDate hoy = reglas.diaDe(momento);
        TipoMarcacion ultimaDeHoy = ultima
                .filter(u -> reglas.diaDe(u.fechaHora()).equals(hoy))
                .map(UltimaMarcacion::tipo)
                .orElse(null);
        TipoMarcacion tipo = TipoMarcacion.siguienteDespuesDe(ultimaDeHoy);

        // La validación también cuenta como latido.
        tokens.guardar(token);
        marcaciones.guardar(new Marcacion(null, equipo.companyId(), empleado.id(), equipo.id(), tipo,
                momento, solicitud.ipEquipo(), solicitud.foto()));
        equipo.registrarLatido(solicitud.ipEquipo(), momento);
        equipos.guardar(equipo);

        return new ResultadoMarcacion(empleado.nombre(), empleado.iniciales(), empleado.cargo(), tipo, momento);
    }
}
