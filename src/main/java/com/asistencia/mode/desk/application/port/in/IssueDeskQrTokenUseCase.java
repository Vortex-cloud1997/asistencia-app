package com.asistencia.mode.desk.application.port.in;

import java.time.Instant;
import java.util.UUID;

/** La PC del empleado pide su QR cada pocos segundos (modo escritorio). Cada pedido mantiene viva la sesión. */
public interface IssueDeskQrTokenUseCase {

    /** @param ipOrigen la de la PC: se guarda en el token como dato, sin validar la red */
    DeskQr generar(String tokenSesion, String ipOrigen);

    /** @param renovarEnSegundos cuándo pedir el siguiente (lo decide el servidor) */
    record DeskQr(UUID token, Instant expiraEn, long renovarEnSegundos) {
    }
}
