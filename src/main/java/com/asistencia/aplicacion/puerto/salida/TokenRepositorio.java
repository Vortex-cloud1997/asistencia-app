package com.asistencia.aplicacion.puerto.salida;

import com.asistencia.dominio.modelo.TokenQr;

import java.util.Optional;
import java.util.UUID;

public interface TokenRepositorio {

    void guardar(TokenQr token);

    /** Bloquea la fila del token hasta el fin de la transacción: un uso concurrente lo verá usado. */
    Optional<TokenQr> porValorParaUsar(UUID valor);
}
