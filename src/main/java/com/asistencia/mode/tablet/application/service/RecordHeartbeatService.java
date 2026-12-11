package com.asistencia.mode.tablet.application.service;

import com.asistencia.mode.tablet.application.port.in.RecordHeartbeatUseCase;
import com.asistencia.mode.tablet.application.port.out.DeviceRepository;
import com.asistencia.core.application.port.out.SecretProtector;
import com.asistencia.core.domain.exception.AttendanceException;
import com.asistencia.core.domain.exception.AttendanceException.Reason;
import com.asistencia.mode.tablet.domain.model.Device;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

import java.time.Clock;

@ApplicationScoped
public class RecordHeartbeatService implements RecordHeartbeatUseCase {

    private final DeviceRepository equipos;
    private final SecretProtector secretos;
    private final Clock reloj;

    public RecordHeartbeatService(DeviceRepository equipos, SecretProtector secretos, Clock reloj) {
        this.equipos = equipos;
        this.secretos = secretos;
        this.reloj = reloj;
    }

    @Override
    @Transactional
    public void registrar(String llaveEquipo, String ip) {
        // Sin llave válida no hay latido: evita registrar una IP ajena como la de la empresa.
        Device equipo = equipos.porHuellaLlave(secretos.huellaDeLlave(llaveEquipo))
                .orElseThrow(() -> new AttendanceException(Reason.EQUIPO_NO_AUTORIZADO));
        equipo.exigirActivo();
        equipo.registrarLatido(ip, reloj.instant());
        equipos.guardar(equipo);
    }
}
