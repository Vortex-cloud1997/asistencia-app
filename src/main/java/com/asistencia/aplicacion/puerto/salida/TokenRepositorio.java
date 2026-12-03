package com.asistencia.aplicacion.puerto.salida;

import com.asistencia.dominio.modelo.TokenQr;

import java.util.Optional;
import java.util.UUID;

public interface TokenRepositorio {

    void guardar(TokenQr token);

    Optional<TokenQr> porValor(UUID valor);
}
