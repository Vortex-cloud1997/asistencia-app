package com.asistencia.core.domain.model;

/**
 * La plantilla base del aviso de privacidad: rige en cada empresa mientras no publique la suya. Vive en el código (no
 * en la base) porque es del sistema, igual para todas; si se cambia, se sube {@link #VERSION} y todos los empleados
 * de las empresas que la usan vuelven a ver el aviso.
 *
 * <p>Es una plantilla de partida: antes del primer cliente la revisa un abogado, y cada empresa la ajusta a su caso.
 */
public final class PrivacyNoticeTemplate {

    /** Súbela cada vez que cambie {@link #TEXTO}. */
    public static final int VERSION = 2;   // 2: agrega la dirección de red (IP) de cada marca

    public static final String TEXTO = """
            Aviso de privacidad del registro de asistencia

            Quién es responsable: {empresa} es responsable de los datos que se registran cuando marcas tu entrada y \
            tu salida en esta aplicación.

            Para qué se usan: solo para controlar la asistencia y calcular la jornada de trabajo (atrasos, ausencias, \
            permisos y horas trabajadas), como lo exige la relación laboral. No se usan para otra cosa.

            Qué datos se registran: tu nombre y tu código de empleado; la fecha y la hora de cada marca; la sede o el \
            equipo desde donde marcaste; la dirección de red (IP) desde donde marcaste, como prueba de que estabas en \
            la red de la empresa; y, cuando tu empresa lo tiene activado, la ubicación aproximada del celular y una \
            foto al momento de marcar.

            La foto es solo un respaldo: no se usa para reconocerte de forma automática, no se compara con otras \
            fotos y no se genera ninguna huella o plantilla de tu rostro. Solo la mira una persona de Recursos \
            Humanos si hace falta aclarar una marca.

            Cuánto tiempo se guardan: las fotos y la ubicación se borran solas a los {dias} días de cada marca. \
            Las marcas (fecha, hora, sede y dirección de red) se guardan el tiempo que exige la ley laboral.

            Con quién se comparten: con nadie fuera de {empresa}. El proveedor de la aplicación solo los guarda y los \
            procesa por encargo de {empresa}, sin usarlos para nada propio.

            Tus derechos: puedes pedir ver tus datos, corregirlos, que se eliminen los que ya no hagan falta, \
            oponerte a un uso y recibir una copia. Escribe a {contacto}. Si no te responden o no estás de acuerdo, \
            puedes presentar un reclamo ante la Superintendencia de Protección de Datos Personales.

            Al tocar «Entendido» confirmas que leíste este aviso. Puedes volver a leerlo cuando quieras desde el \
            enlace «Privacidad».""";

    private PrivacyNoticeTemplate() {
    }
}
