package com.asistencia.core.infrastructure.in.rest;

import com.asistencia.core.application.AttendanceRules;
import com.asistencia.core.application.port.in.CurrentSessionUseCase;
import com.asistencia.core.application.port.in.MyAttendanceUseCase;
import com.asistencia.core.application.port.in.MyAttendanceUseCase.MyMonth;
import com.asistencia.core.application.port.in.MyAttendanceUseCase.MyToday;
import com.asistencia.core.domain.error.CoreError;
import com.asistencia.core.domain.model.Employee;
import com.asistencia.core.domain.model.EmployeeSession.Channel;
import com.asistencia.shared.domain.error.DomainException;
import com.asistencia.shared.infrastructure.rest.ApiError;
import jakarta.ws.rs.CookieParam;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.QueryParam;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.parameters.Parameter;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.security.SecurityRequirement;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

import java.time.Clock;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;

/** La asistencia del empleado en su app: la misma que ve RR. HH., siempre de quien tiene la sesión. */
@Path("/api/mi-asistencia")
@Tag(name = "Mi asistencia", description = "Lo que el empleado ve de sí mismo en la app")
public class MyAttendanceResource {

    private final CurrentSessionUseCase sesionActual;
    private final MyAttendanceUseCase asistencia;
    private final AttendanceRules reglas;
    private final Clock reloj;

    public MyAttendanceResource(CurrentSessionUseCase sesionActual, MyAttendanceUseCase asistencia,
                                AttendanceRules reglas, Clock reloj) {
        this.sesionActual = sesionActual;
        this.asistencia = asistencia;
        this.reglas = reglas;
        this.reloj = reloj;
    }

    @GET
    @SecurityRequirement(name = SessionResource.ESQUEMA)
    @Operation(summary = "Mis marcaciones de un mes",
            description = "Cada día del mes con su estado (asistió, atraso, ausente, permiso, feriado…), calculado "
                    + "igual que las novedades de nómina, y sus marcas (también las corregidas por RR. HH., con el "
                    + "motivo). Sin coordenadas. El mes en curso y los 2 anteriores.")
    @APIResponse(responseCode = "200", description = "El mes",
            content = @Content(schema = @Schema(implementation = MyMonth.class)))
    @APIResponse(responseCode = "400", description = "Mes no disponible (MES_NO_DISPONIBLE) o mal escrito",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    @APIResponse(responseCode = "401", description = "Sin sesión del celular, o sesión vencida, reemplazada o revocada",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    public MyMonth month(@Parameter(hidden = true) @CookieParam(SessionCookie.NOMBRE) String sesion,
                         @Parameter(description = "AAAA-MM; por defecto, el mes en curso", example = "2026-12")
                         @QueryParam("mes") String mes) {
        Employee yo = sesionActual.current(sesion, Channel.MOBILE).empleado();
        YearMonth elegido = mes == null || mes.isBlank() ? YearMonth.from(reglas.diaDe(reloj.instant())) : mesDe(mes);
        return asistencia.delMes(yo.companyId(), yo.id(), elegido);
    }

    @GET
    @Path("/hoy")
    @SecurityRequirement(name = SessionResource.ESQUEMA)
    @Operation(summary = "Mi día de hoy y mis avisos",
            description = "Las marcas de hoy y los avisos que correspondan: aún no marca la entrada, le falta la "
                    + "salida, o ayer quedó una jornada sin salida.")
    @APIResponse(responseCode = "200", description = "Hoy",
            content = @Content(schema = @Schema(implementation = MyToday.class)))
    @APIResponse(responseCode = "401", description = "Sin sesión del celular, o sesión vencida, reemplazada o revocada",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    public MyToday today(@Parameter(hidden = true) @CookieParam(SessionCookie.NOMBRE) String sesion) {
        Employee yo = sesionActual.current(sesion, Channel.MOBILE).empleado();
        return asistencia.deHoy(yo.companyId(), yo.id());
    }

    private static YearMonth mesDe(String texto) {
        try {
            return YearMonth.parse(texto.trim());
        } catch (DateTimeParseException e) {
            throw new DomainException(CoreError.DATOS_NO_VALIDOS);
        }
    }
}
