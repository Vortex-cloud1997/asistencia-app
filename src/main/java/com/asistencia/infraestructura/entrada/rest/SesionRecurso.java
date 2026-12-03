package com.asistencia.infraestructura.entrada.rest;

import com.asistencia.aplicacion.puerto.entrada.IniciarSesionCasoDeUso;
import com.asistencia.dominio.modelo.Empleado;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.core.NewCookie;
import jakarta.ws.rs.core.Response;

@Path("/api")
public class SesionRecurso {

    private final IniciarSesionCasoDeUso iniciarSesion;
    private final Sesiones sesiones;

    public SesionRecurso(IniciarSesionCasoDeUso iniciarSesion, Sesiones sesiones) {
        this.iniciarSesion = iniciarSesion;
        this.sesiones = sesiones;
    }

    public record LoginPeticion(String codigo, String pin) {
    }

    /** El frontend guarda el perfil para mostrarlo; la sesión va en la cookie. */
    public record Perfil(String nombre, String iniciales, String cargo, String codigo) {
    }

    @POST
    @Path("/login")
    public Response login(LoginPeticion peticion) {
        Empleado empleado = iniciarSesion.iniciar(peticion.codigo(), peticion.pin());
        return Response.ok(new Perfil(empleado.nombre(), empleado.iniciales(), empleado.cargo(), empleado.codigo()))
                .cookie(cookie(sesiones.crear(empleado.id()), (int) sesiones.segundosDeVida()))
                .build();
    }

    @POST
    @Path("/salir")
    public Response salir() {
        return Response.noContent().cookie(cookie("", 0)).build();   // maxAge 0 = el navegador la borra
    }

    private NewCookie cookie(String valor, int maxAge) {
        return new NewCookie.Builder(Sesiones.COOKIE)
                .value(valor)
                .path("/")
                .httpOnly(true)                       // el JavaScript de la página no la puede leer
                .secure(sesiones.cookieSegura())      // solo por HTTPS (salvo en dev)
                .sameSite(NewCookie.SameSite.STRICT)  // otro sitio no puede usarla a tu nombre
                .maxAge(maxAge)
                .build();
    }
}
