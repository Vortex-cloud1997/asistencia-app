package com.asistencia.core.domain.model;

import com.asistencia.core.domain.error.CoreError;
import com.asistencia.shared.domain.error.DomainException;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * La lista base de feriados nacionales de un año, que mantiene el operador para todas las empresas. Cada empresa la
 * copia y la ajusta (feriados locales, traslados por decreto). Una sola lista por año: cargarla otra vez la reemplaza.
 */
public record HolidayTemplate(int anio, List<Entry> entradas) {

    public HolidayTemplate {
        if (anio < Holiday.ANIO_MINIMO || anio > Holiday.ANIO_MAXIMO || entradas == null || entradas.isEmpty()) {
            throw new DomainException(CoreError.PLANTILLA_DE_FERIADOS_NO_VALIDA);
        }
        Set<LocalDate> vistas = new HashSet<>();
        for (Entry e : entradas) {
            if (e == null || e.fecha().getYear() != anio || !vistas.add(e.fecha())) {
                throw new DomainException(CoreError.PLANTILLA_DE_FERIADOS_NO_VALIDA);   // de otro año o repetida
            }
        }
        entradas = entradas.stream().sorted(Comparator.comparing(Entry::fecha)).toList();
    }

    public record Entry(LocalDate fecha, String nombre) {

        public Entry {
            nombre = nombre == null ? null : nombre.strip();
            if (fecha == null || nombre == null || nombre.isEmpty() || nombre.length() > Holiday.NOMBRE_MAXIMO) {
                throw new DomainException(CoreError.PLANTILLA_DE_FERIADOS_NO_VALIDA);
            }
        }
    }
}
