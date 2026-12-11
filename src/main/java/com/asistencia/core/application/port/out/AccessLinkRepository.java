package com.asistencia.core.application.port.out;

import com.asistencia.core.domain.model.AccessLink;

import java.time.Instant;
import java.util.Optional;

public interface AccessLinkRepository {

    /** Bloquea la fila hasta el fin de la transacción: un enlace no se usa dos veces en paralelo. */
    Optional<AccessLink> porHuellaParaUsar(String tokenHash);

    void guardar(AccessLink link);

    /** Al emitir un enlace nuevo, los anteriores sin usar dejan de servir. */
    void anularPendientes(Long administratorId, Instant ahora);
}
