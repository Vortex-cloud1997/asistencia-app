package com.asistencia.core.application.port.in;

import com.asistencia.core.domain.model.PunchOrigin;
import com.asistencia.core.domain.model.PunchType;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public interface DailyReportUseCase {

    /** La empresa la decide la sesión de la administradora, nunca un parámetro del cliente. */
    List<DailyRecord> consultar(Long companyId, LocalDate fecha);

    /**
     * Para agrupar por persona usar {@code empleadoId}: el nombre puede repetirse.
     * La foto no viaja aquí: {@code conFoto} indica si se puede pedir aparte por {@code marcacionId}.
     * {@code sede}: dónde se marcó (null si fue fuera de zona); {@code otraSede}: no era la del empleado;
     * {@code teletrabajo}: fuera de las sedes en un día de teletrabajo. {@code origen} REMOTE: desde la app, sin QR.
     * {@code datosBorrados}: su foto y su ubicación se borraron por el plazo del aviso de privacidad (que no tenga
     * coordenadas no quiere decir que haya marcado sin ubicación).
     */
    record DailyRecord(Long marcacionId, Long empleadoId, String nombre, String iniciales,
                       PunchType tipo, Instant fechaHora, boolean conFoto,
                       PunchOrigin origen, Location ubicacion, String sede, boolean otraSede, boolean teletrabajo,
                       boolean datosBorrados) {
    }

    /**
     * Dónde estaba el celular (solo en las del modo escritorio; null en las de la tablet).
     * Sin ubicación, latitud, longitud, precisión y distancia son null y {@code fueraDeZona} es true.
     */
    record Location(Double latitud, Double longitud, Integer precisionM, Integer distanciaM, boolean fueraDeZona) {
    }
}
