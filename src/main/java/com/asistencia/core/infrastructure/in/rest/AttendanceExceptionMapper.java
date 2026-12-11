package com.asistencia.core.infrastructure.in.rest;

import com.asistencia.core.domain.exception.AttendanceException;
import com.asistencia.core.domain.model.Administrator;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;

/** Traduce los motivos de negocio a respuestas HTTP. */
@Provider
public class AttendanceExceptionMapper implements ExceptionMapper<AttendanceException> {

    @Override
    public Response toResponse(AttendanceException e) {
        int estado;
        String mensaje;
        switch (e.motivo()) {
            case DEMASIADOS_INTENTOS -> { estado = 429; mensaje = "Demasiados intentos. Espera unos minutos."; }
            case SESION_INVALIDA -> { estado = 401; mensaje = "Vuelve a iniciar sesión."; }
            case SESION_VENCIDA -> { estado = 401; mensaje = "Tu sesión venció por inactividad. Vuelve a ingresar."; }
            case SESION_REEMPLAZADA -> { estado = 401;
                mensaje = "Ingresaste desde otro dispositivo. Vuelve a ingresar para usar este."; }
            case SESION_REVOCADA -> { estado = 401; mensaje = "Tu sesión fue cerrada. Vuelve a ingresar."; }
            case TOKEN_DE_SESION_CERRADA -> { estado = 422;
                mensaje = "Este código es de una sesión cerrada. Abre la app de nuevo."; }
            case CREDENCIALES_INVALIDAS -> { estado = 401; mensaje = "Código o PIN incorrectos."; }
            case EQUIPO_NO_AUTORIZADO -> { estado = 401; mensaje = "Este equipo no está registrado."; }
            case FUERA_DE_RED -> { estado = 403; mensaje = "El celular y la tablet no están en la misma red."; }
            case EMPRESA_NO_ENCONTRADA -> { estado = 404; mensaje = "Empresa no encontrada."; }
            case EMPLEADO_INACTIVO -> { estado = 403; mensaje = "Tu usuario está desactivado. Consulta con Recursos Humanos."; }
            case TOKEN_NO_EXISTE -> { estado = 422; mensaje = "Código QR no válido."; }
            case TOKEN_VENCIDO -> { estado = 422; mensaje = "El código venció. Muestra el nuevo."; }
            case TOKEN_YA_USADO -> { estado = 422; mensaje = "Este código ya se usó."; }
            case MARCACION_MUY_SEGUIDA -> { estado = 409;
                mensaje = "Ya registraste tu marcación hace un momento. Espera un minuto para volver a marcar."; }
            case OPERADOR_NO_AUTORIZADO -> { estado = 401; mensaje = "Llave de operador no válida."; }
            case EQUIPO_NO_ENCONTRADO -> { estado = 404; mensaje = "Equipo no encontrado."; }
            case EMPRESA_YA_EXISTE -> { estado = 409; mensaje = "Ya existe una empresa con ese código."; }
            case DATOS_NO_VALIDOS -> { estado = 400; mensaje = "Revisa los datos enviados."; }
            case ACCESO_INVALIDO -> { estado = 401; mensaje = "Correo o contraseña incorrectos."; }
            case ENLACE_NO_VALIDO -> { estado = 400; mensaje = "El enlace no es válido o ya venció. Pide uno nuevo."; }
            case CONTRASENA_NO_VALIDA -> { estado = 400;
                mensaje = "La contraseña debe tener al menos " + Administrator.CONTRASENA_MINIMA + " caracteres."; }
            case CORREO_YA_REGISTRADO -> { estado = 409; mensaje = "Ya existe una administradora con ese correo."; }
            case ADMINISTRADOR_NO_ENCONTRADO -> { estado = 404; mensaje = "Administradora no encontrada."; }
            case PIN_TEMPORAL -> { estado = 403; mensaje = "Define tu PIN antes de mostrar tu código."; }
            case PIN_NO_VALIDO -> { estado = 400;
                mensaje = "El PIN debe tener 4 dígitos, distinto del temporal y no ser obvio (como 0000 o 1234)."; }
            case PIN_YA_DEFINIDO -> { estado = 409; mensaje = "Tu PIN ya está definido."; }
            case CODIGO_YA_REGISTRADO -> { estado = 409; mensaje = "Ya existe un empleado con ese código en la empresa."; }
            case EMPLEADO_NO_ENCONTRADO -> { estado = 404; mensaje = "Empleado no encontrado."; }
            case FOTO_NO_ENCONTRADA -> { estado = 404; mensaje = "Foto no encontrada."; }
            default -> { estado = 400; mensaje = "Solicitud no válida."; }
        }
        return Response.status(estado)
                .type(MediaType.APPLICATION_JSON)
                .entity(new ApiError(e.motivo().name(), mensaje))
                .build();
    }
}
