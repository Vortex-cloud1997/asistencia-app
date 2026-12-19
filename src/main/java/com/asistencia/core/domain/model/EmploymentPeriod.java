package com.asistencia.core.domain.model;

import java.time.LocalDate;

/**
 * Un tramo en que la persona trabajó en la empresa: desde su ingreso (o reingreso) hasta su baja. Un empleado que se
 * va y vuelve tiene varios; nunca se sobrescriben, así un reporte viejo no cambia.
 *
 * @param hasta null mientras siga trabajando (período abierto)
 */
public record EmploymentPeriod(Long id, Long companyId, Long employeeId, LocalDate desde, LocalDate hasta) {

    public EmploymentPeriod {
        if (desde == null || (hasta != null && hasta.isBefore(desde))) {
            throw new IllegalArgumentException("Un período laboral termina el mismo día que empieza o después");
        }
    }

    public boolean abierto() {
        return hasta == null;
    }

    /** ¿Trabajaba ese día? */
    public boolean contiene(LocalDate dia) {
        return !dia.isBefore(desde) && (hasta == null || !dia.isAfter(hasta));
    }

    EmploymentPeriod cerradoEl(LocalDate fin) {
        return new EmploymentPeriod(id, companyId, employeeId, desde, fin);
    }

    /** Las mismas fechas corregidas (un error al escribir el ingreso o la baja). */
    EmploymentPeriod conFechas(LocalDate nuevoDesde, LocalDate nuevoHasta) {
        return new EmploymentPeriod(id, companyId, employeeId, nuevoDesde, nuevoHasta);
    }

    EmploymentPeriod reabierto() {
        return new EmploymentPeriod(id, companyId, employeeId, desde, null);
    }
}
