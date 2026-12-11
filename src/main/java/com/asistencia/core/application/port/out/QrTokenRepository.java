package com.asistencia.core.application.port.out;

import com.asistencia.core.domain.model.QrToken;

import java.util.Optional;
import java.util.UUID;

public interface QrTokenRepository {

    void guardar(QrToken token);

    /** Bloquea la fila del token hasta el fin de la transacción: un uso concurrente lo verá usado. */
    Optional<QrToken> porValorParaUsar(UUID valor);
}
