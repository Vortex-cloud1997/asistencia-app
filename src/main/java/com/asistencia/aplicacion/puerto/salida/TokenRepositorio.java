package com.asistencia.aplicacion.puerto.salida;

import com.asistencia.dominio.modelo.TokenQr;

import java.util.Optional;
import java.util.UUID;

public interface TokenRepositorio {

    void guardar(TokenQr token);

    /**
     * Obtiene el token para gastarlo. Bloquea su fila hasta que termine la
     * transacción actual: otra solicitud con el mismo token espera y luego lo ve usado.
     * Debe llamarse dentro de una transacción.
     */
    Optional<TokenQr> porValorParaUsar(UUID valor);
}
