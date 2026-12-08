package com.asistencia.aplicacion.servicio;

import com.asistencia.aplicacion.puerto.entrada.IniciarSesionCasoDeUso;
import com.asistencia.aplicacion.puerto.salida.CompanyRepository;
import com.asistencia.aplicacion.puerto.salida.EmpleadoRepositorio;
import com.asistencia.aplicacion.puerto.salida.ProtectorDeSecretos;
import com.asistencia.dominio.excepcion.AsistenciaException;
import com.asistencia.dominio.excepcion.AsistenciaException.Motivo;
import com.asistencia.dominio.modelo.Company;
import com.asistencia.dominio.modelo.Empleado;
import jakarta.enterprise.context.ApplicationScoped;

@ApplicationScoped
public class IniciarSesionServicio implements IniciarSesionCasoDeUso {

    private final CompanyRepository companies;
    private final EmpleadoRepositorio empleados;
    private final ProtectorDeSecretos secretos;

    public IniciarSesionServicio(CompanyRepository companies, EmpleadoRepositorio empleados,
                                 ProtectorDeSecretos secretos) {
        this.companies = companies;
        this.empleados = empleados;
        this.secretos = secretos;
    }

    @Override
    public Empleado iniciar(String empresa, String codigo, String pin) {
        // Mismo error en todos los casos para no revelar qué empresas o códigos existen.
        return companies.byCode(empresa)
                .filter(Company::active)
                .flatMap(company -> empleados.porCodigo(company.id(), codigo))
                .filter(Empleado::activo)
                .filter(empleado -> secretos.pinCoincide(pin, empleado.pinHash()))
                .orElseThrow(() -> new AsistenciaException(Motivo.CREDENCIALES_INVALIDAS));
    }
}
