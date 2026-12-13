package com.asistencia.mode.desk.application.service;

import com.asistencia.core.application.port.out.MobileDeviceGuard;
import com.asistencia.core.application.port.out.SecretProtector;
import com.asistencia.core.domain.model.Company;
import com.asistencia.core.domain.model.Employee;
import com.asistencia.core.domain.model.PunchMode;
import com.asistencia.mode.desk.application.port.out.MobileDeviceRepository;
import com.asistencia.mode.desk.domain.error.DeskError;
import com.asistencia.mode.desk.domain.model.MobileDevice;
import com.asistencia.shared.domain.error.DomainException;
import jakarta.enterprise.context.ApplicationScoped;

import java.time.Instant;
import java.util.Optional;

/**
 * Modo escritorio: el empleado marca solo desde su celular registrado.
 * <ul>
 *   <li>Sin celular registrado: este queda registrado (se le entrega un secreto para su cookie).</li>
 *   <li>Con celular registrado: el secreto de la cookie debe ser el suyo.</li>
 * </ul>
 * En el modo tablet no exige nada: el celular solo muestra el QR y la tablet valida.
 */
@ApplicationScoped
public class RegisteredPhoneGuard implements MobileDeviceGuard {

    private final MobileDeviceRepository celulares;
    private final SecretProtector secretos;

    public RegisteredPhoneGuard(MobileDeviceRepository celulares, SecretProtector secretos) {
        this.celulares = celulares;
        this.secretos = secretos;
    }

    @Override
    public Optional<String> alIngresar(Company empresa, Employee empleado, String secretoDelCelular, Instant ahora) {
        if (empresa.punchMode() != PunchMode.DESK) {
            return Optional.empty();
        }
        Optional<MobileDevice> registrado = celulares.activeFor(empleado.id());
        if (registrado.isEmpty()) {
            String secreto = secretos.nuevoSecretoAleatorio();
            celulares.save(MobileDevice.register(empresa.id(), empleado.id(), secretos.huellaDeLlave(secreto), ahora));
            return Optional.of(secreto);
        }
        boolean esElMismo = secretoDelCelular != null && !secretoDelCelular.isBlank()
                && registrado.get().matches(secretos.huellaDeLlave(secretoDelCelular));
        if (!esElMismo) {
            throw new DomainException(DeskError.DISPOSITIVO_NO_REGISTRADO);
        }
        return Optional.empty();
    }
}
