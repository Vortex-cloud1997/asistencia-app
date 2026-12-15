package com.asistencia.mode.desk.application.service;

import com.asistencia.core.application.port.out.CompanyRepository;
import com.asistencia.core.application.port.out.OfficeSiteRepository;
import com.asistencia.core.domain.error.CoreError;
import com.asistencia.core.domain.model.Company;
import com.asistencia.core.domain.model.OfficeLocation;
import com.asistencia.core.domain.model.OfficeSite;
import com.asistencia.core.domain.model.PunchMode;
import com.asistencia.mode.desk.application.port.in.ConfigureDeskModeUseCase;
import com.asistencia.shared.domain.error.DomainException;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

/**
 * El modo escritorio usa la ubicación de la sede principal de la empresa. Mientras el panel no administre
 * varias sedes, activar el modo es fijar esa ubicación (como antes con «la oficina»).
 */
@ApplicationScoped
public class ConfigureDeskModeService implements ConfigureDeskModeUseCase {

    private final CompanyRepository companies;
    private final OfficeSiteRepository sedes;

    public ConfigureDeskModeService(CompanyRepository companies, OfficeSiteRepository sedes) {
        this.companies = companies;
        this.sedes = sedes;
    }

    @Override
    @Transactional
    public DeskSettings activar(String codigoEmpresa, Double latitud, Double longitud, Integer radioMetros) {
        if (latitud == null || longitud == null || radioMetros == null) {
            throw new DomainException(CoreError.DATOS_NO_VALIDOS);
        }
        OfficeLocation ubicacion = new OfficeLocation(latitud, longitud, radioMetros);   // valida los rangos
        Company empresa = empresa(codigoEmpresa);
        OfficeSite principal = sedes.guardar(principal(empresa).conUbicacion(ubicacion));
        companies.updatePunchMode(empresa.enModoEscritorio());
        return aSettings(empresa, principal.ubicacion());
    }

    @Override
    public DeskSettings consultar(String codigoEmpresa) {
        Company empresa = empresa(codigoEmpresa);
        OfficeLocation ubicacion = principal(empresa).ubicacion();
        if (empresa.punchMode() != PunchMode.DESK || ubicacion == null) {
            throw new DomainException(CoreError.EMPRESA_NO_ENCONTRADA);   // no hay ubicación que mostrar
        }
        return aSettings(empresa, ubicacion);
    }

    /** Vuelve al modo tablet. Las sedes conservan su ubicación (las tablets no la usan). */
    @Override
    @Transactional
    public void desactivar(String codigoEmpresa) {
        companies.updatePunchMode(empresa(codigoEmpresa).enModoTablet());
    }

    @Override
    public PunchSettings ajustes(String codigoEmpresa) {
        Company empresa = empresa(codigoEmpresa);
        OfficeLocation oficina = principal(empresa).ubicacion();
        return empresa.punchMode() != PunchMode.DESK || oficina == null
                ? new PunchSettings(empresa.punchMode().name(), null, null, null)
                : new PunchSettings(empresa.punchMode().name(), oficina.latitud(), oficina.longitud(), oficina.radioMetros());
    }

    private Company empresa(String codigo) {
        return companies.byCode(codigo).orElseThrow(() -> new DomainException(CoreError.EMPRESA_NO_ENCONTRADA));
    }

    private OfficeSite principal(Company empresa) {
        return sedes.principalDe(empresa.id()).orElseThrow(() -> new DomainException(CoreError.EMPRESA_NO_ENCONTRADA));
    }

    private static DeskSettings aSettings(Company empresa, OfficeLocation oficina) {
        return new DeskSettings(empresa.code(), oficina.latitud(), oficina.longitud(), oficina.radioMetros());
    }
}
