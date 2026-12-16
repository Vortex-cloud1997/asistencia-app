package com.asistencia.core.infrastructure.out.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

import java.time.LocalTime;

/** Un día que se trabaja (1 = lunes … 7 = domingo). */
@Embeddable
public class ScheduleDayEmbeddable {

    @Column(name = "dia_semana", nullable = false)
    public int diaSemana;

    @Column(nullable = false)
    public LocalTime entrada;

    @Column(nullable = false)
    public LocalTime salida;
}
