package com.asistencia.core.domain.model;

import com.asistencia.core.domain.error.CoreError;
import com.asistencia.shared.domain.error.DomainException;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Reglas de negocio de una empresa. Mientras la ADMIN no las guarde, la empresa usa las del despliegue
 * (las propiedades de siempre). La zona horaria sigue siendo global.
 *
 * @param intervaloMinimo   tiempo mínimo entre dos marcaciones del mismo empleado
 * @param duracionMaxima    una ENTRADA más vieja que esto ya no espera su SALIDA: la marca abre otra jornada
 * @param fueraDeZona       qué hacer si se marca desde el celular lejos de las sedes o sin ubicación
 * @param validarRed        la tablet compara la red del celular con la suya (false: modo demo)
 * @param version           cuántas veces se guardaron (0: nunca, son las del despliegue). Evita pisar el cambio
 *                          de otra administradora
 */
public record CompanyRules(Duration intervaloMinimo, Duration duracionMaxima, OutOfZonePolicy fueraDeZona,
                           boolean validarRed, int version) {

    public static final Duration INTERVALO_MINIMO = Duration.ofSeconds(10);
    public static final Duration INTERVALO_MAXIMO = Duration.ofMinutes(30);
    public static final int HORAS_MINIMAS = 2;
    public static final int HORAS_MAXIMAS = 24;

    public CompanyRules {
        boolean validas = intervaloMinimo != null && duracionMaxima != null && fueraDeZona != null
                && intervaloMinimo.toNanos() % 1_000_000_000L == 0
                && intervaloMinimo.compareTo(INTERVALO_MINIMO) >= 0
                && intervaloMinimo.compareTo(INTERVALO_MAXIMO) <= 0
                && duracionMaxima.toMinutesPart() == 0 && duracionMaxima.toSecondsPart() == 0
                && duracionMaxima.toHours() >= HORAS_MINIMAS && duracionMaxima.toHours() <= HORAS_MAXIMAS
                && version >= 0;
        if (!validas) {
            throw new DomainException(CoreError.REGLAS_NO_VALIDAS);
        }
    }

    /** Las reglas que pide la ADMIN, si las vio en la versión actual. La versión sube al guardarlas. */
    public CompanyRules cambiadas(Integer intervaloS, Integer horasMaximas, OutOfZonePolicy nuevaPolitica,
                                  Boolean nuevaValidarRed, Integer versionVista) {
        if (versionVista == null || versionVista != version) {
            throw new DomainException(CoreError.REGLAS_CAMBIARON);
        }
        if (intervaloS == null || horasMaximas == null || nuevaPolitica == null || nuevaValidarRed == null) {
            throw new DomainException(CoreError.REGLAS_NO_VALIDAS);
        }
        return new CompanyRules(Duration.ofSeconds(intervaloS), Duration.ofHours(horasMaximas), nuevaPolitica,
                nuevaValidarRed, version + 1);
    }

    /** Solo los campos que cambiaron, con su valor antes y después, en el orden del panel. */
    public Map<String, AuditEntry.Change> diferenciasCon(CompanyRules nuevas) {
        Map<String, AuditEntry.Change> cambios = new LinkedHashMap<>();
        anotar(cambios, "minIntervalSeconds", intervaloMinimo.toSeconds(), nuevas.intervaloMinimo.toSeconds());
        anotar(cambios, "maxWorkdayHours", duracionMaxima.toHours(), nuevas.duracionMaxima.toHours());
        anotar(cambios, "outOfZone", fueraDeZona.name(), nuevas.fueraDeZona.name());
        anotar(cambios, "validateNetwork", validarRed, nuevas.validarRed);
        return cambios;
    }

    private static void anotar(Map<String, AuditEntry.Change> cambios, String campo, Object antes, Object despues) {
        if (!Objects.equals(antes, despues)) {
            cambios.put(campo, new AuditEntry.Change(antes, despues));
        }
    }
}
