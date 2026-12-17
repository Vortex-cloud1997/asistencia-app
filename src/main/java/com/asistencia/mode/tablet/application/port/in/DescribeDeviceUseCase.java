package com.asistencia.mode.tablet.application.port.in;

/** Lo que la tablet muestra en su encabezado: de qué empresa y de qué sede es. */
public interface DescribeDeviceUseCase {

    DeviceIdentity describir(String llaveEquipo);

    /** Solo nombres para mostrar: nunca la llave ni la IP. */
    record DeviceIdentity(String empresa, String sede) {
    }
}
