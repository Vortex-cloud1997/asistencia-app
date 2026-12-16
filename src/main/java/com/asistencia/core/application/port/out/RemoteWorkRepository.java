package com.asistencia.core.application.port.out;

import com.asistencia.core.domain.model.RemoteWorkPeriod;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public interface RemoteWorkRepository {

    /** Los períodos del empleado que terminan hoy o después, por fecha de inicio. */
    List<RemoteWorkPeriod> vigentesYFuturos(Long employeeId, LocalDate hoy);

    /** Los empleados de la empresa que hoy están en teletrabajo, con el último día de su período. */
    Map<Long, LocalDate> enTeletrabajoHoy(Long companyId, LocalDate hoy);

    boolean enTeletrabajo(Long employeeId, LocalDate dia);

    Optional<RemoteWorkPeriod> deLaEmpresa(Long companyId, Long periodId);

    RemoteWorkPeriod guardar(RemoteWorkPeriod periodo);

    void borrar(Long periodId);
}
