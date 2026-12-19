package com.asistencia.core.domain.model;

import com.asistencia.core.domain.error.CoreError;
import com.asistencia.shared.domain.error.DomainException;

import java.time.LocalDate;

/**
 * Un feriado de la empresa: ese día no se trabaja, así que nadie queda ausente (las marcas se registran igual y
 * después sirven para las horas extras). Puede ser una fecha pasada: si se olvidó cargarlo, al agregarlo desaparecen
 * las ausencias de ese día.
 *
 * @param origen PLANTILLA si vino de la lista base del operador; MANUAL si la ADMIN lo agregó
 */
public record Holiday(Long id, Long companyId, LocalDate fecha, String nombre, Origin origen) {

    public static final int NOMBRE_MAXIMO = 80;
    /** Años que se aceptan: un feriado de otro siglo es un error de tipeo. */
    public static final int ANIO_MINIMO = 2020;
    public static final int ANIO_MAXIMO = 2100;

    public Holiday {
        nombre = nombre == null ? null : nombre.strip();
        if (fecha == null || fecha.getYear() < ANIO_MINIMO || fecha.getYear() > ANIO_MAXIMO
                || nombre == null || nombre.isEmpty() || nombre.length() > NOMBRE_MAXIMO || origen == null) {
            throw new DomainException(CoreError.FERIADO_NO_VALIDO);
        }
    }

    public static Holiday manual(Long companyId, LocalDate fecha, String nombre) {
        return new Holiday(null, companyId, fecha, nombre, Origin.MANUAL);
    }

    public static Holiday dePlantilla(Long companyId, HolidayTemplate.Entry entrada) {
        return new Holiday(null, companyId, entrada.fecha(), entrada.nombre(), Origin.PLANTILLA);
    }

    /** La misma fila con otra fecha o nombre: deja de ser «de la plantilla» si cambió. */
    public Holiday cambiado(LocalDate nuevaFecha, String nuevoNombre) {
        Holiday nuevo = new Holiday(id, companyId, nuevaFecha, nuevoNombre, Origin.MANUAL);   // valida
        return nuevo.fecha().equals(fecha) && nuevo.nombre().equals(nombre) ? this : nuevo;
    }

    public enum Origin {
        PLANTILLA,
        MANUAL
    }
}
