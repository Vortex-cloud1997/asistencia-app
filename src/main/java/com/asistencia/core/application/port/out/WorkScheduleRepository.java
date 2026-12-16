package com.asistencia.core.application.port.out;

import com.asistencia.core.domain.model.WorkSchedule;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface WorkScheduleRepository {

    /** La versión que rige ese día: la de fecha más reciente que no sea posterior. */
    Optional<WorkSchedule> vigenteEl(Long companyId, LocalDate dia);

    /** Las versiones que empiezan después de ese día, de la más próxima a la más lejana. */
    List<WorkSchedule> posterioresA(Long companyId, LocalDate dia);

    Optional<WorkSchedule> conFecha(Long companyId, LocalDate desde);

    Optional<WorkSchedule> deLaEmpresa(Long companyId, Long id);

    /** Bloquea la fila de la empresa hasta el fin de la transacción: dos cambios de horario van en fila. */
    void bloquearEmpresa(Long companyId);

    /** Si ya hay una versión con esa fecha, la reemplaza; si no, la crea. */
    WorkSchedule guardar(WorkSchedule horario);

    void borrar(Long id);
}
