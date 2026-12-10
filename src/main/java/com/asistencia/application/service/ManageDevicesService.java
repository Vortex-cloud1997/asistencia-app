package com.asistencia.application.service;

import com.asistencia.application.port.in.ManageDevicesUseCase;
import com.asistencia.application.port.out.CompanyRepository;
import com.asistencia.application.port.out.DeviceRepository;
import com.asistencia.application.port.out.SecretProtector;
import com.asistencia.domain.exception.AttendanceException;
import com.asistencia.domain.exception.AttendanceException.Reason;
import com.asistencia.domain.model.Company;
import com.asistencia.domain.model.Device;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

import java.util.List;

@ApplicationScoped
public class ManageDevicesService implements ManageDevicesUseCase {

    private final CompanyRepository companies;
    private final DeviceRepository devices;
    private final SecretProtector secrets;

    public ManageDevicesService(CompanyRepository companies, DeviceRepository devices, SecretProtector secrets) {
        this.companies = companies;
        this.devices = devices;
        this.secrets = secrets;
    }

    @Override
    @Transactional
    public RegisteredDevice register(String companyCode, String name) {
        Company company = company(companyCode);
        String key = secrets.nuevoSecretoAleatorio();
        Device device = devices.guardar(Device.nuevo(company.id(), name, secrets.huellaDeLlave(key)));
        return new RegisteredDevice(device.id(), device.nombre(), key);
    }

    @Override
    public List<DeviceSummary> list(String companyCode) {
        return devices.deEmpresa(company(companyCode).id()).stream()
                .map(d -> new DeviceSummary(d.id(), d.nombre(), d.activo(), d.ultimoLatido()))
                .toList();
    }

    @Override
    @Transactional
    public void deactivate(Long deviceId) {
        Device device = devices.porId(deviceId)
                .orElseThrow(() -> new AttendanceException(Reason.EQUIPO_NO_ENCONTRADO));
        device.desactivar();
        devices.guardar(device);
    }

    private Company company(String code) {
        return companies.byCode(code).orElseThrow(() -> new AttendanceException(Reason.EMPRESA_NO_ENCONTRADA));
    }
}
