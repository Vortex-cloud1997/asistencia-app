package com.asistencia.mode.desk.application.service;

import com.asistencia.core.application.port.out.AuditLog;
import com.asistencia.core.application.port.out.CompanyRepository;
import com.asistencia.core.application.port.out.OfficeSiteRepository;
import com.asistencia.core.domain.error.CoreError;
import com.asistencia.core.domain.model.AuditEntry.Actor;
import com.asistencia.core.domain.model.AuditEntry.Change;
import com.asistencia.core.domain.model.AuditEntry;
import com.asistencia.core.domain.model.Company;
import com.asistencia.core.domain.model.OfficeLocation;
import com.asistencia.core.domain.model.OfficeSite;
import com.asistencia.core.domain.model.PunchMode;
import com.asistencia.mode.desk.application.port.in.ConfigureDeskModeUseCase;
import com.asistencia.mode.desk.domain.model.DeskAuditAction;
import com.asistencia.shared.domain.error.DomainException;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * El modo escritorio usa la ubicación de la sede principal de la empresa. Mientras el panel no administre
 * varias sedes, activar el modo es fijar esa ubicación (como antes con «la oficina»).
 */
@ApplicationScoped
public class ConfigureDeskModeService implements ConfigureDeskModeUseCase {

    private final CompanyRepository companies;
    private final OfficeSiteRepository sedes;
    private final AuditLog auditoria;
    private final Clock reloj;

    public ConfigureDeskModeService(CompanyRepository companies, OfficeSiteRepository sedes, AuditLog auditoria,
                                    Clock reloj) {
        this.companies = companies;
        this.sedes = sedes;
        this.auditoria = auditoria;
        this.reloj = reloj;
    }

    @Override
    @Transactional
    public DeskSettings activar(String codigoEmpresa, Double latitud, Double longitud, Integer radioMetros,
                                Actor quien, String ip) {
        if (latitud == null || longitud == null || radioMetros == null) {
            throw new DomainException(CoreError.DATOS_NO_VALIDOS);
        }
        OfficeLocation ubicacion = new OfficeLocation(latitud, longitud, radioMetros);   // valida los rangos
        Company empresa = empresa(codigoEmpresa);
        OfficeSite antes = principal(empresa);
        OfficeSite principal = sedes.guardar(antes.conUbicacion(ubicacion));
        companies.updatePunchMode(empresa.enModoEscritorio());

        Map<String, Change> cambios = new LinkedHashMap<>();
        anotar(cambios, "punchMode", empresa.punchMode().name(), PunchMode.DESK.name());
        OfficeLocation a = antes.ubicacion();
        anotar(cambios, "latitude", a == null ? null : a.latitud(), ubicacion.latitud());
        anotar(cambios, "longitude", a == null ? null : a.longitud(), ubicacion.longitud());
        anotar(cambios, "radiusM", a == null ? null : a.radioMetros(), ubicacion.radioMetros());
        if (!cambios.isEmpty()) {
            auditoria.registrar(AuditEntry.nueva(empresa.id(), quien, DeskAuditAction.DESK_MODE_CONFIGURED, empresa.id(),
                    null, cambios, ip, reloj.instant()));
        }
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
    public void desactivar(String codigoEmpresa, Actor quien, String ip) {
        Company empresa = empresa(codigoEmpresa);
        companies.updatePunchMode(empresa.enModoTablet());
        if (empresa.punchMode() != PunchMode.TABLET) {
            auditoria.registrar(AuditEntry.nueva(empresa.id(), quien, DeskAuditAction.DESK_MODE_DISABLED, empresa.id(),
                    null, Map.of("punchMode", new Change(empresa.punchMode().name(), PunchMode.TABLET.name())), ip,
                    reloj.instant()));
        }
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

    private static void anotar(Map<String, Change> cambios, String campo, Object antes, Object despues) {
        if (!Objects.equals(antes, despues)) {
            cambios.put(campo, new Change(antes, despues));
        }
    }

    private static DeskSettings aSettings(Company empresa, OfficeLocation oficina) {
        return new DeskSettings(empresa.code(), oficina.latitud(), oficina.longitud(), oficina.radioMetros());
    }
}
