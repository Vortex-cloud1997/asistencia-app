package com.asistencia.aplicacion.puerto.salida;

import java.time.Instant;

public interface LoginFailureRepository {

    void record(String companyCode, String employeeCode, String ip, Instant at);

    long countForAccountSince(String companyCode, String employeeCode, Instant since);

    long countForIpSince(String ip, Instant since);
}
