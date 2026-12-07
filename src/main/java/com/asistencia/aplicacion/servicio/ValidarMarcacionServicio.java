package com.asistencia.aplicacion.servicio;

import com.asistencia.aplicacion.ReglasAsistencia;
import com.asistencia.aplicacion.puerto.entrada.ValidarMarcacionCasoDeUso;
import com.asistencia.aplicacion.puerto.salida.EmpleadoRepositorio;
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
    private final Clock reloj;

    public ValidarMarcacionServicio(TokenRepositorio tokens, EquipoRepositorio equipos,
                                    EmpleadoRepositorio empleados, MarcacionRepositorio marcaciones,
                                    ProtectorDeSecretos secretos, ReglasAsistencia reglas, Clock reloj) {
        this.tokens = tokens;
        this.equipos = equipos;
        this.empleados = empleados;
        this.marcaciones = marcaciones;
        this.secretos = secretos;
        this.reglas = reglas;
        this.reloj = reloj;
    }

    @Override
    @Transactional   // si algo falla, no queda nada a medias (ni el token gastado)
    public ResultadoMarcacion validar(SolicitudMarcacion solicitud) {
        Instant ahora = reloj.instant();

        // 1. ¿Es una tablet registrada?
        Equipo equipo = equipos.porHuellaLlave(secretos.huellaDeLlave(solicitud.llaveEquipo()))
                .orElseThrow(() -> new AsistenciaException(Motivo.EQUIPO_NO_AUTORIZADO));

        // 2. ¿El token existe, sigue vivo y no se usó?
        TokenQr token = tokens.porValorParaUsar(solicitud.token())
                .orElseThrow(() -> new AsistenciaException(Motivo.TOKEN_NO_EXISTE));
        token.usar(ahora);

        // 3. La decisión de seguridad: misma red, medida en el mismo instante
        if (reglas.validarRed() && !PoliticaDeRed.mismaRed(token.ipOrigen(), solicitud.ipEquipo())) {
            throw new AsistenciaException(Motivo.FUERA_DE_RED);
        }

        // 4. ¿Entrada o salida? Depende de la última marcación de hoy (hora de la empresa).
        //    Se bloquea al empleado ANTES de consultar: si llegan dos tokens suyos a la vez,
        //    el segundo espera y ve la marcación del primero (nunca dos ENTRADA seguidas).
        Empleado empleado = empleados.porIdParaMarcar(token.empleadoId())
                .orElseThrow(() -> new AsistenciaException(Motivo.TOKEN_NO_EXISTE));
        // Un token emitido ANTES de desactivarlo tampoco sirve
        empleado.exigirActivo();
        // La hora de la marcación se toma DESPUÉS del bloqueo: así sigue el orden real en que
        // se procesan. Si se usara "ahora" (tomado al llegar), una solicitud que esperó el bloqueo
        // quedaría con una hora ANTERIOR a la marcación que la hizo esperar.
        Instant momento = reloj.instant();
        Optional<UltimaMarcacion> ultima = marcaciones.ultimaDe(empleado.id());

        // 4a. ¿Pasó el intervalo mínimo desde su última marcación (aunque sea de ayer)?
        ultima.ifPresent(u -> u.exigirIntervalo(momento, reglas.intervaloMinimoMarcacion()));

        // 4b. Se alterna solo dentro del mismo día: si la última es de otro día, toca ENTRADA.
        LocalDate hoy = reglas.diaDe(momento);
        TipoMarcacion ultimaDeHoy = ultima
                .filter(u -> reglas.diaDe(u.fechaHora()).equals(hoy))
                .map(UltimaMarcacion::tipo)
                .orElse(null);
        TipoMarcacion tipo = TipoMarcacion.siguienteDespuesDe(ultimaDeHoy);

        // 5. Guardar todo. La validación también cuenta como latido de la tablet.
        tokens.guardar(token);
        marcaciones.guardar(new Marcacion(null, empleado.id(), equipo.id(), tipo,
                momento, solicitud.ipEquipo(), solicitud.foto()));
        equipo.registrarLatido(solicitud.ipEquipo(), momento);
        equipos.guardar(equipo);

        return new ResultadoMarcacion(empleado.nombre(), empleado.iniciales(), empleado.cargo(), tipo, momento);
    }
}
