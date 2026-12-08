package com.asistencia.aplicacion.servicio;

import com.asistencia.aplicacion.ReglasAsistencia;
import com.asistencia.aplicacion.puerto.entrada.ConsultarDiaCasoDeUso;
import com.asistencia.aplicacion.puerto.salida.CompanyRepository;
import com.asistencia.aplicacion.puerto.salida.MarcacionRepositorio;
import com.asistencia.dominio.excepcion.AsistenciaException;
import com.asistencia.dominio.excepcion.AsistenciaException.Motivo;
import com.asistencia.dominio.modelo.Company;
import jakarta.enterprise.context.ApplicationScoped;

import java.time.LocalDate;
import java.util.List;

@ApplicationScoped
public class ConsultarDiaServicio implements ConsultarDiaCasoDeUso {

    private final CompanyRepository companies;
    private final MarcacionRepositorio marcaciones;
    private final ReglasAsistencia reglas;

    public ConsultarDiaServicio(CompanyRepository companies, MarcacionRepositorio marcaciones,
                                ReglasAsistencia reglas) {
        this.companies = companies;
        this.marcaciones = marcaciones;
        this.reglas = reglas;
    }

    @Override
    public List<RegistroDelDia> consultar(String empresa, LocalDate fecha) {
        // Sin autenticación de supervisor, el reporte abierto solo se permite con una única empresa activa.
        if (companies.countActive() != 1) {
            throw new AsistenciaException(Motivo.SUPERVISOR_REQUERIDO);
        }
        Company company = companies.byCode(empresa)
                .filter(Company::active)
                .orElseThrow(() -> new AsistenciaException(Motivo.EMPRESA_NO_ENCONTRADA));
        return marcaciones.registrosEntre(company.id(), reglas.inicioDe(fecha), reglas.finDe(fecha));
    }
}
