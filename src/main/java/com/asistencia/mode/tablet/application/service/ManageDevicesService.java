package com.asistencia.mode.tablet.application.service;

import com.asistencia.core.application.port.out.CompanyRepository;
import com.asistencia.core.application.port.out.OfficeSiteRepository;
import com.asistencia.core.application.port.out.SecretProtector;
import com.asistencia.core.domain.error.CoreError;
import com.asistencia.core.domain.model.Company;
import com.asistencia.core.domain.model.OfficeSite;
import com.asistencia.mode.tablet.application.port.in.ManageDevicesUseCase;
import com.asistencia.mode.tablet.application.port.out.DeviceRepository;
import com.asistencia.mode.tablet.domain.error.TabletError;
import com.asistencia.mode.tablet.domain.model.Device;
import com.asistencia.shared.domain.error.DomainException;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

import java.util.List;

@ApplicationScoped
public class ManageDevicesService implements ManageDevicesUseCase {

    private final CompanyRepository companies;
    private final DeviceRepository devices;
    private final SecretProtector secrets;
    private final OfficeSiteRepository sites;

    public ManageDevicesService(CompanyRepository companies, DeviceRepository devices, SecretProtector secrets,
                                OfficeSiteRepository sites) {
        this.companies = companies;
        this.devices = devices;
        this.secrets = secrets;
        this.sites = sites;
    }

    @Override
    @Transactional
    public RegisteredDevice register(String companyCode, String name, Long siteId) {
        Company company = company(companyCode);
        String key = secrets.nuevoSecretoAleatorio();
        Long site = (siteId == null ? sites.principalDe(company.id()) : sites.deLaEmpresa(company.id(), siteId))
                .filter(OfficeSite::activa)
                .orElseThrow(() -> new DomainException(CoreError.SEDE_NO_ENCONTRADA)).id();
        Device device = devices.guardar(Device.nuevo(company.id(), site, name, secrets.huellaDeLlave(key)));
        return new RegisteredDevice(device.id(), device.nombre(), key);
    }

    @Override
    public List<DeviceSummary> list(String companyCode) {
        return devices.deEmpresa(company(companyCode).id()).stream()
                .map(d -> new DeviceSummary(d.id(), d.nombre(), d.activo(), d.ultimoLatido(), d.siteId()))
                .toList();
    }

    @Override
    @Transactional
    public void deactivate(Long deviceId) {
        Device device = devices.porId(deviceId)
                .orElseThrow(() -> new DomainException(TabletError.EQUIPO_NO_ENCONTRADO));
        device.desactivar();
        devices.guardar(device);
    }

    private Company company(String code) {
        return companies.byCode(code).orElseThrow(() -> new DomainException(CoreError.EMPRESA_NO_ENCONTRADA));
    }
}
