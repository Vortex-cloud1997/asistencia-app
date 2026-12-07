package com.asistencia.aplicacion.servicio;

import com.asistencia.aplicacion.puerto.entrada.IniciarSesionCasoDeUso;
import com.asistencia.aplicacion.puerto.salida.EmpleadoRepositorio;
import com.asistencia.aplicacion.puerto.salida.ProtectorDeSecretos;
import com.asistencia.dominio.excepcion.AsistenciaException;
import com.asistencia.dominio.excepcion.AsistenciaException.Motivo;
import com.asistencia.dominio.modelo.Empleado;
import jakarta.enterprise.context.ApplicationScoped;

@ApplicationScoped
public class IniciarSesionServicio implements IniciarSesionCasoDeUso {

    private final EmpleadoRepositorio empleados;
    private final ProtectorDeSecretos secretos;

    public IniciarSesionServicio(EmpleadoRepositorio empleados, ProtectorDeSecretos secretos) {
        this.empleados = empleados;
        this.secretos = secretos;
    }

    @Override
    public Empleado iniciar(String codigo, String pin) {
        // Mismo error en todos los casos para no revelar qué códigos existen.
        return empleados.porCodigo(codigo)
                .filter(Empleado::activo)
                .filter(empleado -> secretos.pinCoincide(pin, empleado.pinHash()))
                .orElseThrow(() -> new AsistenciaException(Motivo.CREDENCIALES_INVALIDAS));
    }
}
