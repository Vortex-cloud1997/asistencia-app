package com.asistencia.mode.tablet.application.service;

import com.asistencia.core.application.port.out.CompanyRepository;
import com.asistencia.core.application.port.out.OfficeSiteRepository;
import com.asistencia.core.application.port.out.SecretProtector;
import com.asistencia.core.domain.model.Company;
import com.asistencia.core.domain.model.OfficeSite;
import com.asistencia.mode.tablet.application.port.in.DescribeDeviceUseCase;
import com.asistencia.mode.tablet.application.port.out.DeviceRepository;
import com.asistencia.mode.tablet.domain.error.TabletError;
import com.asistencia.mode.tablet.domain.model.Device;
import com.asistencia.shared.domain.error.DomainException;
import jakarta.enterprise.context.ApplicationScoped;

@ApplicationScoped
public class DescribeDeviceService implements DescribeDeviceUseCase {

    private final DeviceRepository equipos;
    private final SecretProtector secretos;
    private final CompanyRepository empresas;
    private final OfficeSiteRepository sedes;

    public DescribeDeviceService(DeviceRepository equipos, SecretProtector secretos, CompanyRepository empresas,
                                 OfficeSiteRepository sedes) {
        this.equipos = equipos;
        this.secretos = secretos;
        this.empresas = empresas;
        this.sedes = sedes;
    }

    @Override
    public DeviceIdentity describir(String llaveEquipo) {
        // Mismas reglas que el latido: sin llave válida y activa, no se revela de quién es la tablet.
        if (llaveEquipo == null || llaveEquipo.isBlank()) {
            throw new DomainException(TabletError.EQUIPO_NO_AUTORIZADO);
        }
        Device equipo = equipos.porHuellaLlave(secretos.huellaDeLlave(llaveEquipo))
                .orElseThrow(() -> new DomainException(TabletError.EQUIPO_NO_AUTORIZADO));
        equipo.exigirActivo();
        String empresa = empresas.byId(equipo.companyId()).map(Company::name).orElse(null);
        String sede = equipo.siteId() == null ? null
                : sedes.deLaEmpresa(equipo.companyId(), equipo.siteId()).map(OfficeSite::nombre).orElse(null);
        return new DeviceIdentity(empresa, sede);
    }
}
