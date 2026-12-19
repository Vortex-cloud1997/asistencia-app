package com.asistencia.mode.tablet.application.service;

import com.asistencia.core.application.port.out.AuditLog;
import com.asistencia.core.application.port.out.CompanyRepository;
import com.asistencia.core.application.port.out.OfficeSiteRepository;
import com.asistencia.core.application.port.out.SecretProtector;
import com.asistencia.core.domain.error.CoreError;
import com.asistencia.core.domain.model.AuditEntry.Actor;
import com.asistencia.core.domain.model.AuditEntry.Change;
import com.asistencia.core.domain.model.AuditEntry;
import com.asistencia.core.domain.model.Company;
import com.asistencia.core.domain.model.OfficeSite;
import com.asistencia.mode.tablet.application.port.in.ManageDevicesUseCase;
import com.asistencia.mode.tablet.application.port.out.DeviceRepository;
import com.asistencia.mode.tablet.domain.error.TabletError;
import com.asistencia.mode.tablet.domain.model.Device;
import com.asistencia.mode.tablet.domain.model.TabletAuditAction;
import com.asistencia.shared.domain.error.DomainException;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@ApplicationScoped
public class ManageDevicesService implements ManageDevicesUseCase {

    private final CompanyRepository companies;
    private final DeviceRepository devices;
    private final SecretProtector secrets;
    private final OfficeSiteRepository sites;
    private final AuditLog auditoria;
    private final Clock reloj;

    public ManageDevicesService(CompanyRepository companies, DeviceRepository devices, SecretProtector secrets,
                                OfficeSiteRepository sites, AuditLog auditoria, Clock reloj) {
        this.companies = companies;
        this.devices = devices;
        this.secrets = secrets;
        this.sites = sites;
        this.auditoria = auditoria;
        this.reloj = reloj;
    }

    @Override
    @Transactional
    public RegisteredDevice register(String companyCode, String name, Long siteId, Actor quien, String ip) {
        Company company = company(companyCode);
        String key = secrets.nuevoSecretoAleatorio();
        OfficeSite site = (siteId == null ? sites.principalDe(company.id()) : sites.deLaEmpresa(company.id(), siteId))
                .filter(OfficeSite::activa)
                .orElseThrow(() -> new DomainException(CoreError.SEDE_NO_ENCONTRADA));
        Device device = devices.guardar(Device.nuevo(company.id(), site.id(), name, secrets.huellaDeLlave(key)));
        // La llave solo viaja en la respuesta: nunca en la bitácora
        auditar(device, TabletAuditAction.TABLET_REGISTERED, quien, ip, Map.of("site", Change.nuevo(site.nombre())));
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
    public void deactivate(Long deviceId, Actor quien, String ip) {
        Device device = devices.porId(deviceId)
                .orElseThrow(() -> new DomainException(TabletError.EQUIPO_NO_ENCONTRADO));
        boolean estabaActiva = device.activo();
        device.desactivar();
        devices.guardar(device);
        auditar(device, TabletAuditAction.TABLET_DEACTIVATED, quien, ip,
                Map.of("active", new Change(estabaActiva, false)));
    }

    /** Cada fila lleva primero el nombre de la tablet (una copia). */
    private void auditar(Device device, TabletAuditAction accion, Actor quien, String ip, Map<String, Change> cambios) {
        Map<String, Change> conNombre = new LinkedHashMap<>();
        conNombre.put("tablet", Change.nuevo(device.nombre()));
        conNombre.putAll(cambios);
        auditoria.registrar(AuditEntry.nueva(device.companyId(), quien, accion, device.id(), null, conNombre, ip,
                reloj.instant()));
    }

    private Company company(String code) {
        return companies.byCode(code).orElseThrow(() -> new DomainException(CoreError.EMPRESA_NO_ENCONTRADA));
    }
}
