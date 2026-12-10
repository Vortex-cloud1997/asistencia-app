package com.asistencia.aplicacion.servicio;

import com.asistencia.aplicacion.puerto.entrada.ManageDevicesUseCase;
import com.asistencia.aplicacion.puerto.salida.CompanyRepository;
import com.asistencia.aplicacion.puerto.salida.EquipoRepositorio;
import com.asistencia.aplicacion.puerto.salida.ProtectorDeSecretos;
import com.asistencia.dominio.excepcion.AsistenciaException;
import com.asistencia.dominio.excepcion.AsistenciaException.Motivo;
import com.asistencia.dominio.modelo.Company;
import com.asistencia.dominio.modelo.Equipo;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

import java.util.List;

@ApplicationScoped
public class ManageDevicesService implements ManageDevicesUseCase {

    private final CompanyRepository companies;
    private final EquipoRepositorio devices;
    private final ProtectorDeSecretos secrets;

    public ManageDevicesService(CompanyRepository companies, EquipoRepositorio devices, ProtectorDeSecretos secrets) {
        this.companies = companies;
        this.devices = devices;
        this.secrets = secrets;
    }

    @Override
    @Transactional
    public RegisteredDevice register(String companyCode, String name) {
        Company company = company(companyCode);
        String key = secrets.nuevoSecretoAleatorio();
        Equipo device = devices.guardar(Equipo.nuevo(company.id(), name, secrets.huellaDeLlave(key)));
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
        Equipo device = devices.porId(deviceId)
                .orElseThrow(() -> new AsistenciaException(Motivo.EQUIPO_NO_ENCONTRADO));
        device.desactivar();
        devices.guardar(device);
    }

    private Company company(String code) {
        return companies.byCode(code).orElseThrow(() -> new AsistenciaException(Motivo.EMPRESA_NO_ENCONTRADA));
    }
}
