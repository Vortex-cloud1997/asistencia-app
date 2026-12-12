package com.asistencia.mode.desk.application.service;

import com.asistencia.core.application.port.out.CompanyRepository;
import com.asistencia.core.domain.error.CoreError;
import com.asistencia.core.domain.model.Company;
import com.asistencia.core.domain.model.OfficeLocation;
import com.asistencia.core.domain.model.PunchMode;
import com.asistencia.mode.desk.application.port.in.ConfigureDeskModeUseCase;
import com.asistencia.shared.domain.error.DomainException;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

@ApplicationScoped
public class ConfigureDeskModeService implements ConfigureDeskModeUseCase {

    private final CompanyRepository companies;

    public ConfigureDeskModeService(CompanyRepository companies) {
        this.companies = companies;
    }

    @Override
    @Transactional
    public DeskSettings activar(String codigoEmpresa, Double latitud, Double longitud, Integer radioMetros) {
        if (latitud == null || longitud == null || radioMetros == null) {
            throw new DomainException(CoreError.DATOS_NO_VALIDOS);
        }
        OfficeLocation ubicacion = new OfficeLocation(latitud, longitud, radioMetros);   // valida los rangos
        Company empresa = empresa(codigoEmpresa).enModoEscritorio(ubicacion);
        companies.updatePunchMode(empresa);
        return aSettings(empresa);
    }

    @Override
    public DeskSettings consultar(String codigoEmpresa) {
        Company empresa = empresa(codigoEmpresa);
        if (empresa.punchMode() != PunchMode.DESK) {
            throw new DomainException(CoreError.EMPRESA_NO_ENCONTRADA);   // no hay ubicación que mostrar
        }
        return aSettings(empresa);
    }

    @Override
    @Transactional
    public void desactivar(String codigoEmpresa) {
        companies.updatePunchMode(empresa(codigoEmpresa).enModoTablet());
    }

    @Override
    public PunchSettings ajustes(String codigoEmpresa) {
        Company empresa = empresa(codigoEmpresa);
        OfficeLocation oficina = empresa.oficina();
        return oficina == null
                ? new PunchSettings(empresa.punchMode().name(), null, null, null)
                : new PunchSettings(empresa.punchMode().name(), oficina.latitud(), oficina.longitud(), oficina.radioMetros());
    }

    private Company empresa(String codigo) {
        return companies.byCode(codigo).orElseThrow(() -> new DomainException(CoreError.EMPRESA_NO_ENCONTRADA));
    }

    private static DeskSettings aSettings(Company empresa) {
        OfficeLocation oficina = empresa.oficina();
        return new DeskSettings(empresa.code(), oficina.latitud(), oficina.longitud(), oficina.radioMetros());
    }
}
