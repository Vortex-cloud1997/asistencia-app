# Asistencia con QR · API

Servicio de registro de **entrada y salida** de empleados. El celular del empleado muestra un **QR de un solo uso** y una **tablet en la entrada** lo lee y valida que ambos estén en la **red de la empresa**. Reemplaza al reloj biométrico sin instalar una app de tienda: todo funciona desde el navegador.

> **Estado:** prototipo (v0.1.0). Datos de prueba ficticios. No usar en producción sin revisar la sección [Seguridad](#seguridad).

## Contenido

- [Cómo funciona](#cómo-funciona)
- [Pantallas y URLs](#pantallas-y-urls)
- [Arquitectura](#arquitectura)
- [Tecnologías](#tecnologías)
- [Arranque rápido](#arranque-rápido)
- [Configuración](#configuración)
- [API](#api)
- [Probar con curl](#probar-con-curl)
- [Datos de prueba](#datos-de-prueba)
- [Seguridad](#seguridad)
- [Estructura del proyecto](#estructura-del-proyecto)
- [Convenciones](#convenciones)
- [Hoja de ruta](#hoja-de-ruta)

## Cómo funciona

```mermaid
sequenceDiagram
    autonumber
    participant T as Tablet (entrada)
    participant C as Celular (empleado)
    participant S as API
    T->>S: POST /api/latido (cada 60 s, con su llave)
    Note over S: Anota la IP de origen como<br/>"la IP actual de la empresa"
    C->>S: POST /api/login (código + PIN)
    S-->>C: Perfil + cookie de sesión firmada
    loop cada 5–8 s
        C->>S: POST /api/qr/token
        S-->>C: token (vive 15 s) + estado de la red
    end
    C-->>T: Muestra el QR en pantalla (sin red)
    T->>S: POST /api/validar (token + foto)
    Note over S: ¿Token vivo y sin usar?<br/>¿Misma IP que la tablet ahora?<br/>¿Empleado activo? ¿Pasó el intervalo mínimo?<br/>¿ENTRADA o SALIDA?
    S-->>T: Nombre, tipo y hora
```

El servidor vive en la nube y no "ve" la empresa: aprende cuál es su IP pública por el **latido** de la tablet. La comparación de IPs se hace dos veces:

| Momento | Se compara con | Para qué |
|---|---|---|
| Al pedir el QR | IP del último latido (menos de 3 min) | Avisar al empleado: verde o naranja |
| Al validar | IP de la tablet en ese mismo instante | Decisión final de seguridad |

## Pantallas y URLs

Todas las páginas cuelgan de la misma base (en el lab, `https://<host>/asistencia/`). Hay dos formas de marcar. **Cada empleado tiene la suya** (pestaña **Empleados**), así una empresa puede mezclarlas: por ejemplo, el 10 % sin PC con la tablet y el resto desde su PC. La de la empresa (pestaña **Configuración**) es solo la forma por defecto para los empleados nuevos.

| Modo | Cómo se marca | Valida |
|---|---|---|
| **Tablet** (`TABLET`, el de siempre) | El celular del empleado muestra su QR y una tablet en la entrada lo lee | Que el celular y la tablet estén en la red de la empresa |
| **Escritorio** (`DESK`) | La PC de cada empleado muestra el QR y su celular lo escanea | La ubicación del celular (zona elegida en el mapa) |

| Página | URL | Quién la abre | Modo | Estado |
|---|---|---|---|---|
| App del empleado | `/asistencia/?empresa=CODIGO` | Empleado, en su celular (se instala como MarcaQR) | Los dos: en tablet muestra su QR; en escritorio, el botón «Marcar» | ✅ |
| Validador | `/asistencia/validador.html` | La tablet de la entrada (se configura una vez con su llave) | Tablet | ✅ |
| Escritorio | `/asistencia/escritorio.html?empresa=CODIGO` | Empleado, en su PC (sesión propia de 8 h) | Escritorio | ✅ Ingreso, PIN y QR que rota |
| Panel | `/asistencia/panel.html` | Administradoras de la empresa | Los dos | ✅ |
| Activar cuenta | `/asistencia/activar.html#token` | Administradora nueva (llega con su enlace) | Los dos | ✅ |

`CODIGO` es el código público de la empresa (por ejemplo `vmdental`).

**En el panel** (pestaña Asistencia), debajo de cada hora se ve desde dónde se marcó: «Tablet», o «Celular · a 55 m · Ver mapa» (abre OpenStreetMap en el punto; la precisión del GPS aparece al pasar el mouse), con la etiqueta **«Fuera de zona»** cuando corresponde. En el modo escritorio hay además una tarjeta con cuántos marcaron fuera de zona. El CSV del día trae las mismas columnas, más «Marcas del día», **sin el enlace al mapa**: la ubicación del celular se ve en pantalla, pero no sale del panel.

**Asistencia tiene tres vistas.** *Por día* (quién llegó tarde o falta hoy), *Novedades de nómina* (una fila por persona y período, con columnas que suman: días laborables = asistió + justificados + ausencias + pendiente) y *Marcaciones* (cada marca tal cual, para reclamos o para calcular aparte, como almuerzo u horas extras). Las tres salen de las mismas marcaciones y del mismo clasificador de días.

**Marcar en el modo escritorio:** en el celular, «Marcar» → la cámara trasera lee el QR de la PC → la frontal toma una foto de respaldo → se envía con la ubicación. La ubicación se escucha desde que se toca «Marcar» y se usa la lectura **más precisa** que llegue mientras se escanea y se toma la foto (deja de escuchar con una de ±30 m o mejor; si no llega, espera hasta 3 s más y usa la mejor que haya). Dentro de un edificio la primera lectura suele ser gruesa (Wi-Fi o antena, ± decenas de metros): por eso conviene un radio de 100 m o más. El celular muestra «Entrada» o «Salida» en grande y, si estaba lejos de la oficina o sin ubicación, el aviso «fuera de zona». Solo sirve el QR de **la PC del mismo empleado**, desde **su celular registrado**. El sitio necesita permiso de cámara y de ubicación (en el lab, la cabecera `Permissions-Policy` del nginx del celular debe permitir `camera=(self)` y `geolocation=(self)`).

El celular y la PC tienen **sesiones separadas** (cookies `sesion` y `sesion_pc`): entrar en una no cierra la otra, y la de la PC vence antes (8 h sin uso) porque la pantalla puede quedar a la vista.

### Poner en marcha una empresa

1. **Operador** (con la llave, ver [Soporte](#soporte)): crea la empresa y su primera administradora; le entrega el enlace de activación.
2. **ADMIN**, en `panel.html`:
   - **Configuración**: sus **sedes** (la «Oficina principal» ya existe; con «Agregar sede» se suman la sur, la este…, cada una con su punto en el mapa y su radio: 100 m o más dentro de edificios; una sede solo con tablets no necesita ubicación). Luego elige tablet o escritorio: el modo escritorio exige ubicar la sede principal.
   - **Empleados**: los da de alta con su sede; cada uno recibe un PIN temporal. La sede se cambia desde la lista.
   - **Administradoras**: crea al resto del equipo (lectura, soporte u otra ADMIN).
3. **Según el modo:**
   - **Tablet:** el operador registra la tablet y se configura `validador.html` con su llave.
   - **Escritorio:** cada empleado abre `escritorio.html?empresa=CODIGO` en su PC.
4. **Empleados:** abren `/asistencia/?empresa=CODIGO` en el celular, instalan MarcaQR, ingresan con su código y PIN temporal, y definen su PIN.

## Arquitectura

Arquitectura **hexagonal** (puertos y adaptadores), organizada en tres zonas. La guía completa, con las
reglas de dependencias y dónde va cada cosa, está en [ARQUITECTURA.md](ARQUITECTURA.md); `ArchitectureTest`
(ArchUnit) las verifica en cada build.

```
   mode.tablet ─┐                      shared: genérico (errores, cookies, bcrypt, SHA-256, IP del cliente)
                ├──▶ core ──▶ shared   core:   empresas, empleados, sesiones, QR, marcaciones, panel, reporte
   mode.desk  ──┘                      mode:   cada forma de marcar (tablet hoy; escritorio después)

   En cada zona:  infrastructure ──▶ application ──▶ domain (Java puro)
```

Decisiones de diseño:

- **Las reglas viven en el dominio.** "Un token se usa una sola vez y vence" está en `QrToken.usar()`; "una ENTRADA reciente se cierra con SALIDA, también después de medianoche" en `LastPunch.siguiente()`; "los tramos separados por una pausa corta forman una jornada, del día de su primera ENTRADA" en `WorkdayAssembler`; "el empleado debe estar activo" en `Employee.exigirActivo()`; "intervalo mínimo entre marcaciones" en `LastPunch.exigirIntervalo()`.
- **Un solo cálculo para todos.** El estado de un día (asistió, atraso, ausente, permiso, feriado…) lo decide `DayClassifier`, y `AttendanceSummarizer.clasificarDias` arma el detalle día por día del que salen los totales de las novedades de nómina. El reporte del día, las novedades y la app del empleado usan esa misma función: lo que ve RR. HH. y lo que ve el empleado no pueden descuadrar. `MyAttendanceTest` lo comprueba (ver ARQUITECTURA.md §11).
- **Concurrencia con bloqueos pesimistas.** Al validar se bloquean la fila del token (`porValorParaUsar`) y la del empleado (`porIdParaMarcar`) hasta el fin de la transacción: un token no se usa dos veces y las marcaciones de un empleado se procesan en orden. La hora de la marcación se toma después del bloqueo.
- **Las entidades JPA son infraestructura.** `EmployeeEntity` ≠ `Employee`: los adaptadores traducen entre ambas.
- **Concesión pragmática:** los servicios usan `@ApplicationScoped` y `@Transactional`, que son estándares Jakarta, no de Quarkus.
- **Los records de la capa de aplicación no llevan anotaciones de OpenAPI**, para que esa capa no dependa de nada. Si la documentación necesita más detalle, se crean DTOs propios del adaptador REST.

## Tecnologías

| Pieza | Versión |
|---|---|
| Java | 21 |
| Quarkus | 4.0.1 (REST + Jackson, Hibernate ORM con Panache, Flyway, Scheduler, SmallRye Health, SmallRye OpenAPI) |
| PostgreSQL | 17 en el lab; en desarrollo, la que levanta Dev Services |
| Flyway | La que define el BOM de Quarkus (migraciones en `db/migration`) |
| jBCrypt | 0.4 (hash de los PIN) |

## Arranque rápido

**Requisitos:** JDK 21 y Docker o Podman corriendo (Dev Services levanta PostgreSQL solo).

```shell
./mvnw quarkus:dev
```

| Qué | Dónde |
|---|---|
| Credencial del empleado (celular) | <http://localhost:8080/asistencia/?empresa=demo> |
| Validador (tablet de la entrada) | <http://localhost:8080/asistencia/validador.html> |
| Panel de la administradora | <http://localhost:8080/asistencia/panel.html> (ingreso con correo y contraseña) |
| Salud | <http://localhost:8080/asistencia/q/health> |
| Swagger UI | <http://localhost:8080/asistencia/q/swagger-ui> |
| OpenAPI (YAML) | <http://localhost:8080/asistencia/q/openapi> |
| Dev UI | <http://localhost:8080/asistencia/q/dev-ui> |

Dev Services levanta una base nueva al arrancar; Flyway crea el esquema y carga los [datos de prueba](#datos-de-prueba). Hibernate solo valida que el esquema coincida con las entidades (`schema-management.strategy=validate`).

### Probar con un celular real en desarrollo

La cámara solo funciona en `localhost` o por HTTPS, así que el **validador va en la Mac** (con su webcam) y el **celular** abre la credencial por la IP de la Mac en la red local:

```shell
ASISTENCIA_VALIDAR_RED=false ./mvnw quarkus:dev -Dquarkus.http.host=0.0.0.0
```

- `ASISTENCIA_VALIDAR_RED=false` (modo demo): la Mac se ve como `127.0.0.1` y el celular como `192.168.x.x`; sin esto, toda validación daría `FUERA_DE_RED`.
- `quarkus.http.host=0.0.0.0`: deja que otros equipos de la red lleguen a la Mac.
- En el celular: `http://<IP-de-la-Mac>:8080/asistencia/?empresa=demo`.

## Configuración

Toda propiedad se puede sobrescribir con una variable de entorno (mayúsculas, `.` y `-` → `_`).

Las marcadas con **(por empresa)** son solo el **valor por defecto**: cada empresa usa las suyas en cuanto su ADMIN las guarda en *Panel → Configuración → Reglas de marcación* (tabla `company_rules`; cada cambio queda en la bitácora `audit_log`). Mientras no las guarde, sigue estos valores.

| Propiedad | Variable de entorno | Valor | Para qué |
|---|---|---|---|
| `asistencia.vigencia-token` | `ASISTENCIA_VIGENCIA_TOKEN` | `15s` | Cuánto vive un QR. Debe superar la renovación del celular (8 s) con margen |
| `asistencia.renovacion-qr` | `ASISTENCIA_RENOVACION_QR` | `8s` | Cada cuánto el celular pide un QR nuevo. La app no arranca si la vigencia no la supera en ≥ 5 s |
| `asistencia.renovacion-fuera-de-red` | `ASISTENCIA_RENOVACION_FUERA_DE_RED` | `5s` | Cada cuánto revisa de nuevo fuera de la red |
| `asistencia.intervalo-minimo-marcacion` | `ASISTENCIA_INTERVALO_MINIMO_MARCACION` | `60s` | **(por empresa)** Tiempo mínimo entre dos marcaciones del mismo empleado (10 s a 30 min, en segundos enteros) |
| `asistencia.duracion-maxima-jornada` | `ASISTENCIA_DURACION_MAXIMA_JORNADA` | `16h` | **(por empresa)** Horas enteras, de 2 a 24. Una ENTRADA más antigua ya no se cierra con SALIDA: se asume que olvidó salir. Debe superar el turno más largo |
| `asistencia.pausa-maxima-jornada` | `ASISTENCIA_PAUSA_MAXIMA_JORNADA` | `4h` | Una pausa más larga entre SALIDA y ENTRADA empieza otra jornada; una más corta (almuerzo) la continúa. Menor que la duración máxima |
| `asistencia.ventana-latido` | `ASISTENCIA_VENTANA_LATIDO` | `3m` | Hasta cuándo un latido cuenta como reciente |
| `asistencia.zona-horaria` | `ASISTENCIA_ZONA_HORARIA` | `America/Guayaquil` | Dónde empieza y termina "hoy" |
| `asistencia.validar-red` | `ASISTENCIA_VALIDAR_RED` | `true` | **(por empresa)** `false` = **modo demo**: no compara IPs |
| `asistencia.privacidad.dias-fotos` | `ASISTENCIA_PRIVACIDAD_DIAS_FOTOS` | `90` | **(por empresa)** Días que se guardan las fotos y las coordenadas de cada marca mientras la empresa no publique su propio aviso de privacidad (30–365; fuera de rango la app no arranca). Cada empresa elige los suyos al publicar |
| `asistencia.privacidad.borrado-cron` | `ASISTENCIA_PRIVACIDAD_BORRADO_CRON` | `0 0 2 * * ?` | Cuándo corre cada día el borrado de fotos y ubicaciones vencidas, en la hora de `asistencia.zona-horaria` (formato de Quartz). A las 02:00 casi nadie marca. En las pruebas el planificador está apagado (`%test.quarkus.scheduler.enabled=false`) |
| `asistencia.ubicacion.fuera-de-zona` | `ASISTENCIA_UBICACION_FUERA_DE_ZONA` | `REGISTRAR` | **(por empresa)** Modo escritorio, lejos de la oficina o sin ubicación: `REGISTRAR` la marca como «fuera de zona» (visible para la administradora); `RECHAZAR` no la registra (403 `FUERA_DE_ZONA`) |
| `asistencia.sesion.inactividad` | `ASISTENCIA_SESION_INACTIVIDAD` | `360h` (15 días) | La sesión del celular vence tras este tiempo sin actividad |
| `asistencia.sesion.inactividad-escritorio` | `ASISTENCIA_SESION_INACTIVIDAD_ESCRITORIO` | `8h` | La sesión de la PC (modo escritorio) vence tras este tiempo sin actividad |
| `asistencia.sesion.renovar-cada` | `ASISTENCIA_SESION_RENOVAR_CADA` | `1h` | Cada cuánto se registra la actividad en la base |
| `asistencia.login.max-fallos-cuenta` | `ASISTENCIA_LOGIN_MAX_FALLOS_CUENTA` | `5` | Intentos fallidos por empresa + código en la ventana |
| `asistencia.login.max-fallos-ip` | `ASISTENCIA_LOGIN_MAX_FALLOS_IP` | `20` | Intentos fallidos por IP en la ventana |
| `asistencia.login.ventana` | `ASISTENCIA_LOGIN_VENTANA` | `15m` | Ventana del límite de intentos |
| `asistencia.sesion.cookie-segura` | `ASISTENCIA_SESION_COOKIE_SEGURA` | `true` | Cookie solo por HTTPS (`false` en dev) |
| `asistencia.pwa.service-worker` | `ASISTENCIA_PWA_SERVICE_WORKER` | `true` | `false` = **procedimiento correctivo**: el service worker se desinstala solo en los teléfonos |
| `asistencia.public-url` | `ASISTENCIA_PUBLIC_URL` | — (dev: `http://localhost:8080/asistencia`) | Base de los enlaces de activación. Sin ella el enlace sale relativo (`activar.html#…`) |
| `asistencia.admin.inactivity` | `ASISTENCIA_ADMIN_INACTIVITY` | `8h` | La sesión del panel vence tras este tiempo sin uso |
| `asistencia.admin.renew-every` | `ASISTENCIA_ADMIN_RENEW_EVERY` | `5m` | Cada cuánto se registra la actividad del panel en la base |
| `asistencia.admin.link-validity` | `ASISTENCIA_ADMIN_LINK_VALIDITY` | `48h` | Vigencia de un enlace de activación o restablecimiento |
| `asistencia.operator.key-hash` | `ASISTENCIA_OPERATOR_KEY_HASH` | — (dev y test: huellas de llaves públicas) | Huella SHA-256 de la llave del operador. **Sin configurar, `/api/operator` queda cerrado.** En producción, desde un Secret |
| `quarkus.http.root-path` | `QUARKUS_HTTP_ROOT_PATH` | `/asistencia` | Prefijo de todas las rutas |
| `quarkus.flyway.locations` | — (se fija al compilar) | `db/migration` | Migraciones a aplicar. `%dev` suma `db/demo`; `%test`, `db/demo` y `db/test`. **La imagen (lab y PROD) solo aplica `db/migration`** |

## API

La documentación interactiva está en **Swagger UI** (`/q/swagger-ui`). Para probar los endpoints de la tablet, pulsa **Authorize** y pega la llave del equipo. La cookie de sesión se envía sola después de ejecutar `POST /api/login`.

| Método y ruta | Quién | Autenticación | Respuesta |
|---|---|---|---|
| `GET /api/empresas/{code}` | Celular | — (pública) | `200` nombre, logo, color y `punchMode` (`TABLET` o `DESK`; nunca la ubicación) · `404` |
| `POST /api/login` | Celular | — (en modo escritorio, cookie `dispositivo` del celular registrado) | `200` perfil + empresa + cookie; en modo escritorio, el primer ingreso registra el celular y entrega la cookie `dispositivo` · `401` · `403` celular no registrado · `429` |
| `GET /api/yo` | Celular | Cookie `sesion` | `200` perfil + empresa (no renueva la sesión) · `401` |
| `GET /api/version` | Soporte | — | `200` versión desplegada (`version`, SHA corto) y la de la app del empleado (`app`, la `VERSION` de `sw.js`) |
| `POST /api/pin` | Celular | Cookie `sesion` | `204` PIN propio definido (solo con PIN temporal) · `400` · `401` · `409` |
| `POST /api/salir` | Celular | — | `204` |
| `POST /api/escritorio/login` | PC (escritorio) | — | `200` perfil + empresa + cookie `sesion_pc` (solo empresas en modo escritorio) · `401` · `429` |
| `GET /api/escritorio/yo` | PC (escritorio) | Cookie `sesion_pc` | `200` perfil + empresa · `401` |
| `POST /api/escritorio/pin` | PC (escritorio) | Cookie `sesion_pc` | `204` PIN propio definido · `400` · `401` · `409` |
| `POST /api/escritorio/qr` | PC (escritorio) | Cookie `sesion_pc` | `200` token y cuándo renovarlo · `401` · `403` |
| `POST /api/escritorio/salir` | PC (escritorio) | — | `204` (no cierra la sesión del celular) |
| `POST /api/qr/token` | Celular | Cookie `sesion` | `200` token y estado de red · `401` · `403` |
| `POST /api/marcar` | Celular (escritorio) | Cookies `sesion` y `dispositivo` | `200` marcación + `fueraDeZona`, `distanciaM` y `teletrabajo` (lejos de las sedes en un día de teletrabajo: no es fuera de zona ni se rechaza) · `400` · `401` · `403` · `409` · `413` · `422` |
| `POST /api/teletrabajo/marcar` | Celular (quien marca con tablet) | Cookie `sesion` | `200` marcación sin QR, con foto y ubicación, solo en un día de teletrabajo; si cae en una sede cuenta como esa sede · `400` · `401` · `403` `SIN_TELETRABAJO_HOY`/`MARCA_DESDE_SU_PC` · `409` · `413` |
| `GET /api/mi-asistencia?mes=AAAA-MM` | Celular | Cookie `sesion` | `200` su mes, **calculado igual que las novedades de nómina**: cada día con su `status` (los del clasificador), `minutesLate`, feriado, tipo de permiso y sus marcas (también las corregidas por RR. HH., con el motivo; sin coordenadas ni notas), y `totals` (los mismos números que su fila de novedades). Siempre de quien tiene la sesión; el mes en curso y los 2 anteriores · `400 MES_NO_DISPONIBLE` · `401` |
| `GET /api/privacidad` | Celular | Cookie `sesion` | `200` el aviso de privacidad de su empresa ya rellenado (texto plano), su `version` (`base-1`, `empresa-3`…) y si ya lo aceptó · `401` |
| `POST /api/privacidad/aceptar` | Celular | Cookie `sesion` | `200` «Entendido» de la `version` que leyó; desde ahí puede marcar · `401` · `409 AVISO_CAMBIO` (la empresa publicó otra: hay que leerla) |
| `GET /api/mi-asistencia/hoy` | Celular | Cookie `sesion` | `200` su día de hoy y los avisos: `FALTA_ENTRADA`, `FALTA_SALIDA`, `AYER_SIN_SALIDA` · `401` |
| `POST /api/latido` | Tablet | Cabecera `X-Llave-Equipo` | `204` · `401` |
| `POST /api/validar` | Tablet | Cabecera `X-Llave-Equipo` | `200` marcación · `400` · `401` · `403` · `409` · `413` · `422` |
| `POST /api/operator/companies` | Operador | Cabecera `X-Operator-Key` | `201` empresa · `400` · `401` · `409` |
| `POST /api/operator/companies/{code}/devices` | Operador | Cabecera `X-Operator-Key` | `201` tablet con su llave (única vez). Con `siteId` queda en esa sede; sin él, en la principal · `401` · `404` |
| `GET /api/operator/companies/{code}/devices` | Operador | Cabecera `X-Operator-Key` | `200` tablets (sin llaves) · `401` · `404` |
| `POST /api/operator/devices/{id}/deactivate` | Operador | Cabecera `X-Operator-Key` | `204` · `401` · `404` |
| `PUT /api/operator/companies/{code}/desk-settings` | Operador | Cabecera `X-Operator-Key` | `200` modo escritorio activo con `latitude`, `longitude` y `radiusM` (1–50000 m) · `400` · `401` · `404` |
| `GET /api/operator/companies/{code}/desk-settings` | Operador | Cabecera `X-Operator-Key` | `200` ubicación configurada · `401` · `404` (también si está en modo tablet) |
| `DELETE /api/operator/companies/{code}/desk-settings` | Operador | Cabecera `X-Operator-Key` | `204` vuelve al modo tablet y descarta la ubicación · `401` · `404` |
| `GET /api/operator/holiday-templates/{year}` · `PUT` | Operador | Cabecera `X-Operator-Key` | `200` feriados nacionales del año (lista base que las empresas copian). `PUT` reemplaza la lista del año (fechas de ese año, sin repetir, con nombre) y queda en la bitácora · `400 PLANTILLA_DE_FERIADOS_NO_VALIDA` · `401` |
| `POST /api/operator/companies/{code}/administrators` | Operador | Cabecera `X-Operator-Key` | `201` administradora y enlace de activación · `400` · `401` · `404` · `409` |
| `POST /api/operator/administrators/{id}/access-link` | Operador | Cabecera `X-Operator-Key` | `201` enlace nuevo (activación o restablecimiento) · `401` · `404` |
| `POST /api/operator/administrators/{id}/deactivate` | Operador | Cabecera `X-Operator-Key` | `204` · `401` · `404` |
| `POST /api/admin/activate` | Administradora | Token del enlace | `204` · `400` |
| `POST /api/admin/login` | Administradora | — | `200` perfil + cookie `admin_session` · `401` · `429` |
| `GET /api/admin/me` | Administradora (cualquier rol) | Cookie `admin_session` | `200` perfil, rol, `permissions` y empresa · `401` |
| `POST /api/admin/logout` | Administradora | — | `204` |
| `GET /api/admin/employees` | `EMPLOYEE_READ` | Cookie `admin_session` | `200` empleados de su empresa (sin PIN) · `401` · `403` |
| `POST /api/admin/employees` | `EMPLOYEE_WRITE` | Cookie `admin_session` | `201` empleado y PIN temporal (única vez). `startDate`: su fecha de ingreso (por defecto hoy; hasta 366 días atrás o 60 adelante), abre su primer período laboral · `400` `FECHA_DE_INGRESO_NO_VALIDA` · `401` · `403` · `409` |
| `POST /api/admin/employees/{id}/reset-pin` | `PIN_RESET` | Cookie `admin_session` | `200` PIN temporal nuevo; cierra su sesión · `401` · `403` · `404` |
| `POST /api/admin/employees/{id}/deactivate?date=` · `/reactivate?date=` | `EMPLOYEE_WRITE` | Cookie `admin_session` | `204` baja con su último día (no futuro ni anterior al ingreso) o reingreso con su primer día (por defecto hoy). La baja cierra su período laboral; el reingreso abre otro, o reabre el mismo si fue al día siguiente (corrige una baja por error) · `400` `FECHA_DE_BAJA_NO_VALIDA`/`FECHA_DE_INGRESO_NO_VALIDA` · `401` · `403` · `404` · `409` `EMPLEADO_YA_DE_BAJA`/`EMPLEADO_YA_ACTIVO` |
| `GET /api/admin/employees/{id}/employment-periods` | `EMPLOYEE_READ` | Cookie `admin_session` | `200` su historial laboral (`id`, `from`, `to`; `to` null = vigente). Fuera de estos períodos no hay ausencias ni atrasos · `401` · `403` · `404` |
| `PUT /api/admin/employees/{id}/employment-periods/{periodId}` | `EMPLOYEE_WRITE` | Cookie `admin_session` | `200` corrige las fechas de un período (`from`, `to`; un error al escribir el ingreso o la baja) y responde el historial corregido. El abierto sigue abierto (`to` null). No puede cruzarse ni quedar pegado a otro período, ni dejar fuera jornadas (una jornada es del día de su ENTRADA: la salida de madrugada de un turno nocturno no lo impide) o permisos aprobados que estaban dentro. Las novedades de esos días se recalculan · `400` `FECHA_DE_INGRESO_NO_VALIDA`/`FECHA_DE_BAJA_NO_VALIDA` · `401` · `403` · `404` `PERIODO_LABORAL_NO_ENCONTRADO` · `409` `PERIODO_LABORAL_SE_CRUZA`/`PERIODO_LABORAL_DEJA_MARCAS`/`PERIODO_LABORAL_DEJA_PERMISOS` |
| `POST /api/admin/employees/{id}/site` | `EMPLOYEE_WRITE` | Cookie `admin_session` | `204` cambia su sede (`siteId`) · `401` · `403` · `404` · `409` sede desactivada, o sin ubicación para quien marca desde su PC |
| `POST /api/admin/employees/{id}/attendance-control` | `EMPLOYEE_WRITE` | Cookie `admin_session` | `204` con o sin control de horario (`controlled`); sin él (cargos de confianza) nunca tiene atraso. Queda en la bitácora · `400` · `401` · `403` · `404` |
| `POST /api/admin/employees/{id}/punch-mode` | `EMPLOYEE_WRITE` | Cookie `admin_session` | `204` cambia cómo marca (`punchMode`: `TABLET`/`DESK`); a `TABLET` cierra su sesión de la PC · `400` · `401` · `403` · `404` · `409` su sede sin ubicación |
| `GET /api/admin/sites` | `EMPLOYEE_READ` | Cookie `admin_session` | `200` sedes de la empresa (la principal primero), con su ubicación si tienen · `401` · `403` |
| `POST /api/admin/sites` · `PUT /api/admin/sites/{id}` | `COMPANY_SETTINGS` | Cookie `admin_session` | `201`/`200` sede con `name` y, opcional, `latitude`, `longitude`, `radiusM` (las tres o ninguna) · `400` · `401` · `403` · `404` · `409` |
| `POST /api/admin/sites/{id}/deactivate` · `/reactivate` | `COMPANY_SETTINGS` | Cookie `admin_session` | `204` · `401` · `403` · `404` · `409` principal o con empleados activos |
| `GET /api/admin/mobile-devices` | `EMPLOYEE_READ` | Cookie `admin_session` | `200` celulares registrados (`employeeId`, `registeredAt`; nunca el secreto) · `401` · `403` |
| `DELETE /api/admin/mobile-devices/{employeeId}` | `DEVICE_RELEASE` | Cookie `admin_session` | `204` libera el celular y cierra su sesión del celular (idempotente) · `401` · `403` · `404` |
| `GET /api/admin/remote-work?employeeId=` | `EMPLOYEE_READ` | Cookie `admin_session` | `200` períodos de teletrabajo del empleado que no han terminado (`id`, `from`, `to`) · `401` · `403` · `404` |
| `POST /api/admin/remote-work` · `DELETE /api/admin/remote-work/{id}` | `REMOTE_WORK_MANAGE` (solo ADMIN) | Cookie `admin_session` | `201` período (`employeeId`, `from`, `to`, ambos días incluidos; sin motivo) · `204` · `400` · `401` · `403` · `404` · `409` se cruza con otro |
| `GET /api/admin/lateness?date=AAAA-MM-DD` | `REPORT_READ` | Cookie `admin_session` | `200` atrasos del día calculados con el horario que regía ese día: `configured` (false = la empresa no tenía horario), `workingDay`, `start`, `toleranceMinutes` y por empleado que marcó ENTRADA `minutesLate` (0 = a tiempo; null si no aplica) y `exempt`; `holiday` (nombre, si es feriado); `missing`: quienes ya debían haber marcado y no lo hicieron (dentro de su período laboral, con control de horario y sin permiso; `absent` true si ya pasó su hora de salida); `justified`: quienes tienen permiso ese día, con su tipo · `401` · `403` |
| `GET /api/admin/attendance-summary?from=AAAA-MM-DD&to=AAAA-MM-DD` | `REPORT_READ` | Cookie `admin_session` | `200` novedades de nómina por cada persona que trabajó algún día del período, también quien ya está de baja (hasta 62 días; por defecto, el mes actual): `workingDays` = `attendedDays` + `justifiedDays` + `absentDays` + `pendingDays` (días que se trabajan según el horario, dentro de su período laboral y sin feriados), `restDaysWorked` (marcó en descanso o feriado), `lateCount`, `lateMinutes`, `incompleteWorkdays` (jornadas sin salida, sin contar la de hoy) y `workedMinutes` (sin inventar salidas). Cargos de confianza: `controlled` false y null en días y atrasos · `400 PERIODO_NO_VALIDO` · `401` · `403` |
| `GET /api/admin/company/schedule` | `COMPANY_SETTINGS` | Cookie `admin_session` | `200` `current` (el que rige hoy, o null), `upcoming` (programados) y `today` · `401` · `403` |
| `POST /api/admin/company/schedule` · `DELETE /api/admin/company/schedule/{id}` | `COMPANY_SETTINGS` | Cookie `admin_session` | `200` programa una versión desde `from` (hoy o futura; misma fecha = reemplaza) con `toleranceMinutes` (0–120, de gracia: el atraso se cuenta desde que termina) y `days` (solo los que se trabajan: `day`, `start`, `end`) · `204` cancela una que aún no empieza · `400` · `401` · `403` · `404` · `409` `HORARIO_YA_EMPEZO` |
| `GET /api/admin/daily-report?date=AAAA-MM-DD` | `REPORT_READ` | Cookie `admin_session` | `200` marcaciones del día de **su** empresa (sin fotos: `conFoto` indica si hay), con su `origen` (`TABLET`/`DESK`/`REMOTE` desde la app sin QR/`MANUAL` agregada por RR. HH.), la `sede` donde se marcó, si fue `otraSede` y si fue `teletrabajo`, y en las del celular `ubicacion` (coordenadas, precisión, distancia y `fueraDeZona`) · `401` · `403` |
| `GET /api/admin/punches/{id}/photo` | `PHOTO_READ` | Cookie `admin_session` | `200` JPEG de la marcación, sin caché · `401` · `403` · `404` |
| `GET /api/admin/punches?from&to&employeeId&siteId&includeAnnulled` | `REPORT_READ` | Cookie `admin_session` | `200` las marcaciones tal cual, una por fila, sin cuentas (hasta 92 días): hora, tipo, origen, sede (`siteId` filtra por la sede donde se marcó), «fuera de zona», foto sí/no y, si es manual, el motivo. Sin coordenadas ni notas. Solo las válidas, salvo `includeAnnulled=true`. El panel arma el CSV · `400 MARCACIONES_RANGO_NO_VALIDO` · `401` · `403` · `404` empleado o sede de otra empresa |
| `GET /api/admin/punch-corrections/day?employeeId&date` | `REPORT_READ` | Cookie `admin_session` | `200` las marcas de ese empleado ese día, también las anuladas, con el motivo y si fue autocorrección · `401` · `403` · `404` |
| `POST /api/admin/punch-corrections/manual` | `PUNCH_CORRECT` (solo ADMIN) | Cookie `admin_session` | `201` marca manual (`employeeId`, `date`, `time`, `type`, `reason`, `note` opcional): vale como una real (si es tarde, es atraso) y queda con origen `MANUAL`. Solo días del mes en curso, nunca a futuro, dentro de su período laboral · `400` `CORRECCION_NO_VALIDA`/`CORRECCION_FUERA_DEL_MES`/`CORRECCION_FUERA_DEL_EMPLEO` · `401` · `403` · `404` |
| `POST /api/admin/punch-corrections/annulments` | `PUNCH_CORRECT` (solo ADMIN) | Cookie `admin_session` | `204` anula una marca (`punchId`, `reason`, `note` opcional): no se borra, queda tachada y deja de contar · `400` · `401` · `403` · `404 MARCACION_NO_ENCONTRADA` · `409 MARCACION_YA_ANULADA` |
| `GET /api/admin/leaves?employeeId=` | `EMPLOYEE_READ` | Cookie `admin_session` | `200` permisos del empleado desde el inicio del mes pasado, también los anulados · `401` · `403` · `404` |
| `POST /api/admin/leaves` · `POST /api/admin/leaves/{id}/cancel` | `LEAVE_MANAGE` (solo ADMIN) | Cookie `admin_session` | `201` permiso aprobado (`employeeId`, `type`, `from`, `to`, días completos; `note` opcional que nunca va a la bitácora): esos días quedan justificados · `204` anulado (no se borra; esos días vuelven a contar) · `400` `PERMISO_NO_VALIDO`/`PERMISO_FUERA_DEL_EMPLEO` · `401` · `403` · `404` · `409` `PERMISO_SE_CRUZA`/`PERMISO_YA_ANULADO` |
| `GET /api/admin/company/holidays?year=` | `REPORT_READ` | Cookie `admin_session` | `200` feriados de la empresa en el año y `templateAvailable` (si hay lista nacional para importar) · `401` · `403` |
| `POST` · `PUT /{id}` · `DELETE /{id}` `/api/admin/company/holidays` | `COMPANY_SETTINGS` | Cookie `admin_session` | `201`/`200`/`204` agregar, cambiar o quitar un feriado (también con fecha pasada: ese día deja de contar ausencias) · `400 FERIADO_NO_VALIDO` · `401` · `403` · `404` · `409 FERIADO_YA_EXISTE` |
| `GET /api/admin/privacy` | `COMPANY_SETTINGS` | Cookie `admin_session` | `200` el aviso vigente: `text` con los marcadores `{empresa}`, `{contacto}` y `{dias}`, `preview` (como lo lee el empleado), `retentionDays`, `byDefault` (rige la plantilla base) y la `version` que hay que enviar al publicar · `401` · `403` |
| `POST /api/admin/privacy` | `COMPANY_SETTINGS` | Cookie `admin_session` | `200` publica la versión siguiente (`text`, `contact`, `retentionDays` 30–365, `currentVersion`). La anterior queda guardada tal cual y **todos los empleados de la empresa deben volver a aceptar** antes de marcar; queda en la bitácora · `400 AVISO_NO_VALIDO` · `401` · `403` · `409 AVISO_CAMBIO` |
| `POST /api/admin/privacy/preview` | `COMPANY_SETTINGS` | Cookie `admin_session` | `200` el borrador rellenado como lo leería el empleado, sin guardar nada (el panel no tiene un relleno propio) · `400 AVISO_NO_VALIDO` · `401` · `403` |
| `GET /api/admin/privacy/employees/{id}` | `EMPLOYEE_READ` | Cookie `admin_session` | `200` qué versión aceptó y cuándo, y si es la vigente (`upToDate`) · `401` · `403` · `404` |
| `POST /api/admin/company/holidays/import?year=` | `COMPANY_SETTINGS` | Cookie `admin_session` | `200` copia la lista nacional del año sin duplicar fechas (cuántos se agregaron y cuántos ya estaban) · `401` · `403` · `404 PLANTILLA_DE_FERIADOS_NO_ENCONTRADA` |
| `GET /api/admin/company/rules` | `COMPANY_SETTINGS` | Cookie `admin_session` | `200` reglas de marcación: `minIntervalSeconds`, `maxWorkdayHours`, `outOfZone` (`REGISTRAR`/`RECHAZAR`), `validateNetwork`, `version` y `byDefault` (true si aún usa las del despliegue) · `401` · `403` |
| `PUT /api/admin/company/rules` | `COMPANY_SETTINGS` | Cookie `admin_session` | `200` reglas guardadas; se envían todas con la `version` leída. Cada cambio queda en la bitácora con antes y después · `400` `REGLAS_NO_VALIDAS` · `401` · `403` · `409` `REGLAS_CAMBIARON` |
| `GET /api/admin/audit?page&action&employeeId&from&to` | `AUDIT_READ` | Cookie `admin_session` | `200` historial de cambios de **su** empresa, lo más reciente primero, de a 50, con filtros opcionales (acción, empleado afectado y fechas, hasta 3 meses): `at`, `actorType` (`ADMIN`/`OPERATOR`), `actorName`, `action`, `entity`, `employeeId`, `changes` (solo los campos que cambiaron, con `before` y `after`; nunca PIN, llaves, enlaces ni notas) · `400 HISTORIAL_FILTRO_NO_VALIDO` · `401` · `403` |
| `GET /api/admin/company/punch-settings` | `COMPANY_SETTINGS` | Cookie `admin_session` | `200` modo (`TABLET`/`DESK`) y, en escritorio, la ubicación · `401` · `403` |
| `PUT /api/admin/company/desk-settings` | `COMPANY_SETTINGS` | Cookie `admin_session` | `200` modo escritorio con la ubicación elegida en el mapa · `400` · `401` · `403` |
| `DELETE /api/admin/company/desk-settings` | `COMPANY_SETTINGS` | Cookie `admin_session` | `204` vuelve al modo tablet · `401` · `403` |
| `GET /api/admin/administrators` | `ADMIN_MANAGE` | Cookie `admin_session` | `200` administradoras de su empresa con su rol · `401` · `403` |
| `POST /api/admin/administrators` | `ADMIN_MANAGE` | Cookie `admin_session` | `201` administradora y enlace de activación · `400` · `401` · `403` · `409` |
| `POST /api/admin/administrators/{id}/role` | `ADMIN_MANAGE` | Cookie `admin_session` | `204` · `400` · `401` · `403` · `404` · `409` |
| `POST /api/admin/administrators/{id}/deactivate` | `ADMIN_MANAGE` | Cookie `admin_session` | `204` · `401` · `403` · `404` · `409` |
| `POST /api/admin/administrators/{id}/access-link` | `ADMIN_MANAGE` | Cookie `admin_session` | `201` enlace nuevo · `401` · `403` · `404` |
| `POST /api/admin/administrators/{id}/employee` | `ADMIN_MANAGE` | Cookie `admin_session` | `204` indica qué empleado es esa misma persona (`employeeId`, o null para quitarlo). Sirve para la regla de autocorrección: nadie corrige sus propias marcas si hay otra ADMIN activa. Una puede vincularse a sí misma, pero no quitarse ni cambiarse el vínculo (eso lo hace otra ADMIN) · `401` · `403` · `404` · `409` `EMPLEADO_YA_VINCULADO`/`VINCULO_PROPIO` |

**Roles del panel.** En los endpoints de `/api/admin` la columna «Quién» indica el permiso que piden. Cada rol trae estos permisos (la tabla vive en `Administrator.Role`):

| Rol | Para quién | Permisos |
|---|---|---|
| `READER` (lectura) | Gerencia, auditoría | `REPORT_READ`, `PHOTO_READ`, `EMPLOYEE_READ`, `AUDIT_READ` (historial de cambios) |
| `SUPPORT` (soporte) | Equipo de soporte | Lo de lectura + `PIN_RESET` y `DEVICE_RELEASE` (liberar celular) |
| `ADMIN` (administración) | RR. HH., contabilidad | Todos, incluidos `ADMIN_MANAGE`, `REMOTE_WORK_MANAGE`, `LEAVE_MANAGE` (permisos), `PUNCH_CORRECT` (corregir marcaciones) y `COMPANY_SETTINGS` (modo de marcación, sedes, horario, reglas, feriados y aviso de privacidad) |

La administradora que crea el operador siempre es `ADMIN`. Nadie cambia su propio rol ni se da de baja, y siempre queda al menos una `ADMIN` activa por empresa. Un cambio de rol toma efecto en la siguiente petición, sin volver a ingresar.

Todos los errores tienen la misma forma:

```json
{ "motivo": "TOKEN_YA_USADO", "mensaje": "Este código ya se usó." }
```

| `motivo` | HTTP | Cuándo |
|---|---|---|
| `CREDENCIALES_INVALIDAS` | 401 | Empresa, código o PIN incorrectos, o empleado inactivo (mismo error a propósito) |
| `SEDE_NO_ENCONTRADA` · `SEDE_YA_EXISTE` · `SEDE_PRINCIPAL` · `SEDE_CON_EMPLEADOS` · `SEDE_INACTIVA` · `SEDE_PRINCIPAL_SIN_UBICACION` | 404 · 409 | Administración de sedes (ver la API) |
| `MARCA_CON_TABLET` | 403 | Ingreso en la PC (con el código y el PIN correctos) de alguien que marca con la tablet |
| `MARCA_DESDE_SU_PC` | 403 | Pedir el QR del celular siendo alguien que marca desde su PC |
| `SEDE_SIN_UBICACION` | 409 | Poner a marcar desde su PC a alguien cuya sede no tiene ubicación |
| `SIN_TELETRABAJO_HOY` | 403 | Marcar desde la app, sin QR, un día sin teletrabajo |
| `HORARIO_NO_VALIDO` · `HORARIO_FECHA_PASADA` | 400 | Horario sin días, entrada igual a salida, tolerancia fuera de 0–120, o con fecha anterior a hoy (el pasado no se cambia) |
| `HORARIO_YA_EMPEZO` · `HORARIO_NO_ENCONTRADO` | 409 · 404 | Cancelar un horario que ya rige (se reemplaza con otro desde hoy) o de otra empresa |
| `REGLAS_NO_VALIDAS` | 400 | Reglas incompletas o fuera de rango (intervalo de 10 a 1800 s, jornada de 2 a 24 h) |
| `REGLAS_CAMBIARON` | 409 | Se guardaron las reglas con una `version` vieja: otra administradora las cambió antes |
| `TELETRABAJO_FECHAS_NO_VALIDAS` · `TELETRABAJO_SE_CRUZA` · `TELETRABAJO_NO_ENCONTRADO` | 400 · 409 · 404 | Períodos de teletrabajo: fechas invertidas, ya terminadas o de más de un año; cruce con otro período; período de otra empresa o inexistente |
| `SESION_INVALIDA` | 401 | Sin cookie, cookie desconocida o de otro canal (la de la PC no sirve en el celular, ni al revés) |
| `EMPRESA_EN_MODO_TABLET` | 403 | La PC pidió un QR pero la empresa volvió al modo tablet |
| `TOKEN_DE_OTRO_EMPLEADO` | 422 | Modo escritorio: el celular escaneó el QR de la PC de otra persona (el token no se gasta) |
| `FUERA_DE_ZONA` | 403 | Modo escritorio con `RECHAZAR`: lejos de la oficina o sin ubicación |
| `DISPOSITIVO_NO_REGISTRADO` | 403 | Modo escritorio: el empleado ya tiene otro celular registrado (o este perdió su cookie); soporte lo libera desde el panel |
| `SESION_VENCIDA` | 401 | 15 días sin actividad: hay que ingresar de nuevo |
| `SESION_REEMPLAZADA` | 401 | El empleado ingresó desde otro dispositivo (una sola sesión activa) |
| `SESION_REVOCADA` | 401 | Cerró sesión o la revocó soporte |
| `DEMASIADOS_INTENTOS` | 429 | Superó el límite de intentos fallidos de ingreso |
| `TOKEN_DE_SESION_CERRADA` | 422 | El QR se pidió con una sesión que ya no está vigente |
| `EQUIPO_NO_AUTORIZADO` | 401 | Llave de tablet desconocida o tablet desactivada |
| `OPERADOR_NO_AUTORIZADO` | 401 | Falta la llave del operador, no coincide, o el servidor no tiene huella configurada |
| `EMPRESA_YA_EXISTE` | 409 | Alta de empresa con un código ya usado |
| `EQUIPO_NO_ENCONTRADO` | 404 | Desactivar una tablet inexistente |
| `DATOS_NO_VALIDOS` | 400 | Código de empresa, nombre o color con formato no válido |
| `FUERA_DE_RED` | 403 | El celular y la tablet no están en la misma red |
| `EMPRESA_NO_ENCONTRADA` | 404 | Operador con un código de empresa inexistente |
| `ACCESO_INVALIDO` | 401 | Panel: correo o contraseña incorrectos, cuenta sin activar o desactivada (mismo error a propósito) |
| `ENLACE_NO_VALIDO` | 400 | Enlace de acceso usado, vencido, anulado o desconocido (mismo error a propósito) |
| `CONTRASENA_NO_VALIDA` | 400 | Contraseña de menos de 10 caracteres (o más de 72 bytes, el límite de bcrypt) |
| `CORREO_YA_REGISTRADO` | 409 | Ya existe una administradora con ese correo (único en todo el sistema) |
| `ADMINISTRADOR_NO_ENCONTRADO` | 404 | Id de administradora inexistente (o, desde el panel, de otra empresa: mismo error a propósito) |
| `SIN_PERMISO` | 403 | Panel: el rol de la sesión no trae el permiso que pide el endpoint |
| `OPERACION_SOBRE_SI_MISMA` | 409 | Panel: una administradora intentó cambiar su propio rol o darse de baja |
| `ULTIMO_ADMINISTRADOR` | 409 | El cambio dejaría a la empresa sin ninguna `ADMIN` activa |
| `PIN_TEMPORAL` | 403 | Ingresó con un PIN temporal: debe definir el suyo (`POST /api/pin`) antes de pedir un QR |
| `PIN_NO_VALIDO` | 400 | El PIN nuevo no tiene 4 dígitos, es igual al temporal o es obvio (`0000`, `1234`, `4321`…) |
| `PIN_YA_DEFINIDO` | 409 | `POST /api/pin` sin PIN temporal (para cambiarlo, restablecer desde el panel) |
| `CODIGO_YA_REGISTRADO` | 409 | Alta de un empleado con un código ya usado en la empresa |
| `FOTO_NO_ENCONTRADA` | 404 | Marcación sin foto, inexistente o de otra empresa (mismo error a propósito) |
| `EMPLEADO_NO_ENCONTRADO` | 404 | Panel: empleado inexistente o de otra empresa (mismo error a propósito) |
| `EMPLEADO_INACTIVO` | 403 | El empleado fue desactivado: no puede pedir códigos ni marcar, aunque su sesión siga abierta |
| `MARCACION_MUY_SEGUIDA` | 409 | El empleado marcó hace menos del intervalo mínimo de su empresa |
| `FECHA_DE_INGRESO_NO_VALIDA` · `FECHA_DE_BAJA_NO_VALIDA` | 400 | Ingreso de más de 366 días atrás o 60 adelante; baja futura o anterior a su ingreso |
| `EMPLEADO_YA_DE_BAJA` · `EMPLEADO_YA_ACTIVO` | 409 | Dar de baja a quien ya lo está, o reactivar a quien sigue activo |
| `PERIODO_LABORAL_NO_ENCONTRADO` | 404 | Corregir un período de otra empresa o inexistente |
| `PERIODO_LABORAL_SE_CRUZA` · `PERIODO_LABORAL_DEJA_MARCAS` · `PERIODO_LABORAL_DEJA_PERMISOS` | 409 | La corrección se cruza o queda pegada a otro período, o dejaría fuera jornadas o permisos que estaban dentro (si una marca o un permiso están mal, primero se anulan) |
| `PERIODO_NO_VALIDO` | 400 | Novedades de nómina de más de 62 días o con las fechas invertidas |
| `MARCACIONES_RANGO_NO_VALIDO` | 400 | Marcaciones crudas sin fechas, invertidas o de más de 92 días |
| `HISTORIAL_FILTRO_NO_VALIDO` | 400 | Historial con un rango de más de 3 meses o invertido |
| `MES_NO_DISPONIBLE` | 400 | App del empleado: un mes futuro o anterior a los 2 últimos |
| `PERMISO_NO_VALIDO` · `PERMISO_FUERA_DEL_EMPLEO` | 400 | Permiso sin tipo, fechas invertidas o de más de un año, observación larga, o fuera de un mismo período laboral |
| `PERMISO_SE_CRUZA` · `PERMISO_YA_ANULADO` · `PERMISO_NO_ENCONTRADO` | 409 · 409 · 404 | Se cruza con otro permiso aprobado; ya estaba anulado; de otra empresa o inexistente |
| `FERIADO_NO_VALIDO` · `FERIADO_YA_EXISTE` · `FERIADO_NO_ENCONTRADO` | 400 · 409 · 404 | Feriado sin fecha o sin nombre; ya hay uno en esa fecha; de otra empresa o inexistente |
| `PLANTILLA_DE_FERIADOS_NO_VALIDA` · `PLANTILLA_DE_FERIADOS_NO_ENCONTRADA` | 400 · 404 | Lista nacional vacía, con fechas de otro año, repetidas o sin nombre; importar un año sin lista |
| `CORRECCION_NO_VALIDA` · `CORRECCION_FUERA_DEL_MES` · `CORRECCION_FUERA_DEL_EMPLEO` | 400 | Corrección sin tipo, hora o motivo, a futuro o con nota larga; de un día fuera del mes en curso; de un día en que no trabajaba en la empresa |
| `AUTOCORRECCION_NO_PERMITIDA` | 403 | Una ADMIN intentó corregir sus propias marcas habiendo otra ADMIN activa que puede hacerlo |
| `MARCACION_NO_ENCONTRADA` · `MARCACION_YA_ANULADA` | 404 · 409 | Anular una marca de otra empresa o inexistente; o que ya estaba anulada |
| `EMPLEADO_YA_VINCULADO` | 409 | Ese empleado ya figura como la misma persona que otra administradora |
| `VINCULO_PROPIO` | 409 | Una administradora intentó quitar o cambiar su propio vínculo con un empleado (solo otra ADMIN puede) |
| `TOKEN_NO_EXISTE` · `TOKEN_VENCIDO` · `TOKEN_YA_USADO` | 422 | El QR no sirve |
| `SIN_TOKEN` · `FOTO_INVALIDA` | 400 | Falta el token o la foto no es base64 válido |
| `FOTO_MUY_GRANDE` | 413 | La foto supera 200 KB |

`estadoRed` en la respuesta del token:

| Valor | Significa | El celular muestra |
|---|---|---|
| `EN_RED` | Coincide con el último latido de la tablet | QR, aviso verde |
| `FUERA_DE_RED` | Hay latido reciente y no coincide | Pantalla naranja, sin QR (`token` = `null`) |
| `SIN_REFERENCIA` | No hay latido reciente (tablet apagada) | QR; decide la validación |

## Probar con curl

Con `./mvnw quarkus:dev` corriendo. Los 15 segundos de vida del token son justos para copiar a mano; para probar con calma:

```shell
ASISTENCIA_VIGENCIA_TOKEN=2m ./mvnw quarkus:dev
```

**1. Iniciar sesión** (guarda la cookie en `galleta.txt`)

```shell
curl -i -c galleta.txt -H 'Content-Type: application/json' \
  -d '{"empresa":"demo","codigo":"0142","pin":"1234"}' \
  localhost:8080/asistencia/api/login
```
```
HTTP/1.1 200 OK
Set-Cookie: sesion=1.1798921130.i7Pe…;Path=/;Max-Age=2592000;HttpOnly;SameSite=Strict

{"nombre":"María Fernanda López","iniciales":"MF","cargo":"Asistente contable","codigo":"0142"}
```

**2. Latido de la tablet**

```shell
curl -i -X POST -H 'X-Llave-Equipo: demo-llave-tablet-cambiar-en-produccion' \
  localhost:8080/asistencia/api/latido
```
```
HTTP/1.1 204 No Content
```

**3. Pedir un token** (con la cookie)

```shell
curl -s -b galleta.txt -X POST localhost:8080/asistencia/api/qr/token
```
```json
{"token":"dcc7b458-199c-4060-a68a-b06afa634b64","expiraEn":"2026-12-03T20:21:13.729130Z","estadoRed":"EN_RED"}
```

**4. Validar el token** (pega el del paso 3)

```shell
curl -s -H 'X-Llave-Equipo: demo-llave-tablet-cambiar-en-produccion' \
  -H 'Content-Type: application/json' \
  -d '{"token":"PEGA-AQUI-EL-TOKEN"}' \
  localhost:8080/asistencia/api/validar
```
```json
{"nombre":"María Fernanda López","iniciales":"MF","cargo":"Asistente contable","tipo":"ENTRADA","fechaHora":"2026-12-03T20:21:10.914705Z"}
```

Repetir el mismo token devuelve `TOKEN_YA_USADO`; esperar más de la vigencia, `TOKEN_VENCIDO`. Validar otro token del mismo empleado antes de 60 s devuelve `MARCACION_MUY_SEGUIDA`.

**5. Marcaciones del día** (requiere la sesión del panel; ver «Alta de una empresa nueva» para crear una administradora)

```shell
curl -s -c /tmp/panel.txt -H 'Content-Type: application/json' \
  -d '{"email":"contadora@empresa.com","password":"su-contraseña"}' localhost:8080/asistencia/api/admin/login
curl -s -b /tmp/panel.txt 'localhost:8080/asistencia/api/admin/daily-report?date=2026-12-03'
```
```json
[{"marcacionId":1,"empleadoId":1,"nombre":"María Fernanda López","iniciales":"MF","tipo":"ENTRADA","fechaHora":"2026-12-03T20:21:10.914705Z"}]
```

## Datos de prueba

Solo existen en desarrollo (`%dev`) y en las pruebas (`%test`): la imagen que va al lab y a PROD nunca los aplica. Son la empresa **`demo`**, su sede, sus empleados y su tablet (`db/demo/V1_1__empresa_demo.sql`). En el lab y en PROD la primera empresa se crea con la llave del operador.

| Código | Empleado | Cargo |
|---|---|---|
| 0142 | María Fernanda López | Asistente contable |
| 0107 | Carlos Andrade | Bodeguero |
| 0115 | Lucía Paredes | Recepcionista |
| 0121 | Jorge Mendoza | Vendedor |
| 0133 | Andrés Villacís | Chofer |
| 0150 | Paola Guerrero | Cajera |

- **PIN de todos:** `1234`
- **Llave de la tablet:** `demo-llave-tablet-cambiar-en-produccion`

## Pruebas

```shell
./mvnw test
```

`SessionTest` comprueba sesión única (también con ingresos simultáneos), vencimiento por inactividad con un reloj de prueba, salida, revocación por script, QR de una sesión anterior y límite de intentos.

`CompanyIsolationTest` comprueba con dos empresas (`demo` y `beta`, que repiten el código `0142`) que no se mezclan logins, tokens, tablets, referencia de red ni reportes, y que la base rechaza relaciones entre empresas. Requiere Docker o Podman (Dev Services).

`OperatorTest` cubre la llave del operador (sin llave, llave errónea), alta de empresa (repetida, código no válido) y el ciclo de una tablet: su llave nueva sirve para el latido hasta que se desactiva. `OperatorNotConfiguredTest` comprueba que sin huella configurada ninguna llave abre `/api/operator`.

`PunchPhotoTest` comprueba que el reporte no trae los bytes de las fotos, que la administradora recibe la de su empresa sin caché y que otra empresa o alguien sin sesión no la ven.

`EmployeesTest` cubre el módulo Empleados: alta con PIN temporal, QR bloqueado hasta definir el PIN propio (obvio o igual al temporal se rechaza), restablecer cierra la sesión del celular, baja y reactivación conservando el PIN, código único y validado, y aislamiento entre empresas.

`AdministratorTest` cubre el panel: activación con enlace (de un solo uso, vencido, contraseña corta que no gasta el enlace), ingreso con el mismo error para todo fallo, correo único y normalizado, vencimiento a las 8 h, restablecer y desactivar cortan el acceso, límite de intentos, y que usar un enlace nuevo desbloquea la cuenta. En `CompanyIsolationTest`, la administradora de una empresa solo ve las marcaciones de la suya.

`PunchAlternationTest` recorre el flujo completo (latido, QR, validación) adelantando el reloj: turno nocturno que cruza la medianoche, almuerzo con cuatro marcas y salida olvidada.

`CompanyIdentityTest` cubre la identidad de la empresa en la app; `ServiceWorkerTest` y `ServiceWorkerRetirementTest`, el service worker normal y el procedimiento correctivo.

Modo escritorio, sedes y reglas: `DeskSessionTest`, `DeskPunchTest` y `DeskPunchRejectTest` (sesiones de la PC, marcar con ubicación y foto, fuera de zona con `RECHAZAR`), `RegisteredPhoneTest` (celular registrado), `SitesTest` (sedes y «otra sede»), `FormaDeMarcarTest` (tablet o PC por empleado), `TeletrabajoTest` (períodos y marcar desde casa), `CompanyRulesTest` (reglas por empresa y bitácora de solo agregar) y `ScheduleTest` (horario por versiones, tolerancia de gracia, día no laborable, sin control de horario). `RolesTest`, `PermissionCoverageTest` (todo endpoint del panel declara su permiso) y `ArchitectureTest` (zonas y capas) cuidan el orden.

Ausencias y novedades: `EmploymentPeriodsTest` (ingreso, baja y reingreso con fecha), `HolidaysTest` (feriados por empresa y lista nacional), `PrivacyTest` (sin «Entendido» del aviso vigente no hay QR ni marca; lo que publica una empresa no toca a otra; para las demás pruebas que marcan, `PrivacyTestSupport.aceptarAviso`), `PunchDataPurgeTest` (cada empresa borra foto y ubicación con los días de su aviso; la marca se queda con el sello y no pasa a «fuera de zona»), `LeavesTest` (permisos), `AbsencesTest` (ausencias, feriados y permisos en los reportes), `PunchCorrectionsTest` (marca manual, anulación y autocorrección), `RawPunchesTest` (marcaciones crudas sin coordenadas ni notas), `MyAttendanceTest` (la app del empleado **ve lo mismo que RR. HH.**: compara sus totales con las novedades de nómina y su atraso con el reporte del día) y `AuditTest` + `AuditCoverageTest` (toda escritura del panel y del operador queda en la bitácora o declara por qué no).

Pruebas de dominio, sin servidor ni base (milisegundos): `LastPunchTest` (regla de alternancia y su límite), `WorkdayAssemblerTest` (almuerzo, turno nocturno, almuerzo de madrugada, salida olvidada, pausa larga, jornada en curso), `DayClassifierTest` (cada estado de un día), `AttendanceSummarizerTest` (novedades que suman, y que los totales salen del detalle día por día), `EmploymentHistoryTest`, `HolidayTest`, `LeaveRequestTest`, `PunchCorrectionTest` y `AuditEntryTest`.

Frontend: `npm test` (node:test, sin navegador). Prueban los presentadores con una vista falsa, el cálculo de los CSV y que el service worker guarde todos los módulos de la app del empleado.

## Seguridad

Lo que ya hace:

- **QR de un solo uso** que vence a los 15 s: una foto o captura vieja no sirve. Tampoco se puede usar dos veces en paralelo (bloqueo de la fila del token).
- **Marcaciones en orden por empleado** (bloqueo de su fila) e **intervalo mínimo** entre marcaciones: evita dos ENTRADA seguidas y salidas accidentales.
- **Empleado desactivado** no puede pedir códigos ni marcar, aunque su sesión siga abierta.
- **Misma red en el mismo instante:** la IP del celular al pedir el QR debe ser la de la tablet al validar.
- **Foto al marcar,** como evidencia y para disuadir. En el panel solo la ve la administradora de esa empresa: el reporte no trae fotos, cada una se pide aparte (solo las visibles en pantalla) y nunca se guarda en la caché del navegador.
- **PIN con bcrypt** (lento a propósito). **PIN temporal + cambio obligatorio:** el panel genera un PIN al azar (nunca obvio) al dar de alta o restablecer; el servidor no entrega QR hasta que el empleado define el suyo, así nadie más conoce el definitivo. **Llave de la tablet con SHA-256** (larga y aleatoria, se busca por su huella). Una tablet perdida se **desactiva** y su llave deja de servir al instante; sus marcaciones se conservan.
- **Panel de la administradora:** correo y contraseña (bcrypt, mínimo 10 caracteres), sesión en el servidor con cookie propia `admin_session` (`HttpOnly`, `SameSite=Strict`, `Secure`) que vence a las 8 h sin uso, mismo límite de intentos y mismo error para todo fallo. La empresa sale de la sesión: no se puede pedir el reporte de otra.
- **Enlaces de acceso de un solo uso** (48 h): solo se guarda su hash, el token va tras `#` (no viaja al servidor al abrir la página) y la página lo quita de la barra de direcciones. Cada enlace nuevo anula los anteriores; definir la contraseña cierra las sesiones abiertas. Nadie más que la administradora conoce su contraseña.
- **Llave del operador:** el servidor solo conoce su huella, compara en tiempo constante y, sin huella configurada, rechaza todo. No da acceso a empleados ni marcaciones. Cada alta queda en el log, nunca la llave.
- **Sesión en el servidor:** la cookie solo lleva un valor aleatorio de 256 bits (`HttpOnly`, `SameSite=Strict`, `Secure` fuera de dev); en la base se guarda su hash SHA-256. Una sola sesión activa por empleado, vencimiento a los 15 días sin actividad y revocación inmediata. Los QR quedan atados a la sesión que los pidió.
- **Celular registrado (modo escritorio):** el primer ingreso desde el celular lo registra con un secreto aleatorio en la cookie `dispositivo` (`HttpOnly`, `SameSite=Strict`, 400 días); en la base solo queda su huella SHA-256. Con el código y el PIN correctos, otro celular no entra (`DISPOSITIVO_NO_REGISTRADO`) y no cierra la sesión del registrado. Si el empleado cambia o pierde el celular, soporte lo libera en el panel: se cierra su sesión del celular y el próximo que ingrese queda registrado. La PC no registra ni exige celular.
- **Marcar en el modo escritorio:** el QR de la PC vive 15 s y es de un solo uso; solo lo acepta el celular registrado **del mismo empleado** (otro empleado recibe `TOKEN_DE_OTRO_EMPLEADO` y el token queda sin gastar). La tablet no acepta el QR de una PC, ni un celular el QR de otro celular. La ubicación se compara con la oficina (Haversine); la precisión del GPS solo se guarda. Cualquier rechazo deshace todo: el token no se gasta. Limitación conocida: un GPS falso (apps de «ubicación simulada») no se detecta; la foto y la marca «fuera de zona» quedan como respaldo.
- **Límite de intentos de ingreso** por empresa + código y por IP. En el panel, usar un enlace de acceso (activación o restablecimiento) borra los fallos de esa cuenta, no los de la IP.
- **Mismo error** para código inexistente, PIN errado o empleado inactivo.
- **La IP se lee de la conexión**, nunca de un dato del cuerpo de la petición.
- **Nada se borra ni se edita a escondidas:** una marca equivocada se **anula** (queda tachada, con motivo, y deja de contar) y una olvidada se agrega como **manual** (se ve distinta). Solo la ADMIN corrige, solo el mes en curso, y **nadie corrige sus propias marcas** si hay otra ADMIN activa; si es la única, queda marcado «Autocorrección». Lo mismo con los permisos: se anulan, no se borran.
- **Bitácora de solo agregar** (la base rechaza `UPDATE`, `DELETE` y `TRUNCATE`): cada escritura del panel y del operador queda con quién, cuándo y qué cambió. Nunca guarda PIN, llaves, enlaces de activación ni las notas de texto libre. Una prueba hace fallar la build si un endpoint de escritura no audita.
- **Privacidad en lo que se exporta:** ningún CSV ni la app del empleado llevan coordenadas; solo la sede y si la marca fue fuera de zona. Las notas de las correcciones y de los permisos tampoco salen en los reportes.
- **Aviso de privacidad antes de marcar (LOPDP):** cada empleado lee el aviso de su empresa y toca «Entendido» antes de su primera marca; el servidor no entrega QR ni registra una marca sin ese «Entendido» de la versión vigente (`AVISO_PENDIENTE`). Si la empresa no publicó el suyo, rige una plantilla base del sistema (la foto es **solo un respaldo**: sin reconocimiento facial ni plantilla biométrica). Cada versión publicada se guarda tal cual y nunca se cambia, y cada «Entendido» queda con su fecha: la empresa puede mostrar qué texto leyó cada empleado. El texto es plano: la app y el panel lo muestran con `textContent`, nunca como HTML. Todo es por empresa: lo que publica una no se ve ni cambia nada en otra.
- **Las fotos y la ubicación vencen (conservación limitada, LOPDP art. 10):** cada madrugada (`PunchDataPurgeJob`, 02:00 por defecto) a cada marca que pasó los días del aviso vigente de su empresa se le borran la foto, la latitud, la longitud, la precisión y la distancia, en lotes de 500 (transacciones cortas, `SKIP LOCKED`). La marca se queda: quién, cuándo, tipo, sede, otra sede, teletrabajo, fuera de zona y la IP (prueba de la red de la tablet; el aviso lo dice). El sello `datos_borrados_en` evita leer una marca borrada como «sin ubicación»: el panel dice «foto y ubicación borradas por plazo» y «fuera de zona» queda como se decidió al marcar. Correrlo dos veces o en dos réplicas no hace daño, y si el servidor estaba apagado, la pasada siguiente borra lo atrasado. No va en la bitácora (no lo hace una persona): queda en el log, una línea por empresa. Si una empresa baja sus días, esa madrugada se borra lo más antiguo; subirlos no recupera nada (el panel lo advierte al publicar).
- **El empleado ve lo suyo y nada más:** su asistencia sale de su sesión, sin un id en la URL que se pueda cambiar.
- **Aislamiento entre empresas:** cada empleado, tablet, token y marcación pertenece a una empresa; la base impide relaciones entre empresas (llaves foráneas compuestas) y el reporte abierto se bloquea si hay más de una empresa activa.

Pendiente antes de producción:

- [ ] Verificar que nadie pueda **falsificar `X-Forwarded-For`** desde afuera; configurar `quarkus.http.proxy.trusted-proxies`.
- [x] `db/demo` fuera de la imagen: solo se aplica en `%dev` y `%test` (la llave demo es pública).
- [ ] Registrar las tablets reales con el operador.
- [x] Aviso a los empleados sobre la foto y tiempo de retención (aviso de privacidad por empresa, con «Entendido» antes de marcar).
- [x] Borrado diario de fotos y coordenadas pasados los días del aviso vigente de cada empresa.
- [ ] Revisión de la plantilla base del aviso por un abogado y contrato de encargo del tratamiento con cada cliente.
- [ ] Carga masiva de empleados desde Excel (esperando un ejemplo del cliente). El alta individual ya está en el panel.

## App del empleado (MarcaQR)

- **Identidad:** se instala como *MarcaQR* (iconos en `img/pwa/`, maskable con el símbolo dentro de la zona segura). La cabecera selecciona `app.webmanifest?empresa=…` antes de arrancar la app: el servidor valida la empresa activa y genera desde `manifest.json` un `start_url` que conserva su código. No se depende de que la app instalada en iPhone herede el almacenamiento de Safari. Sin empresa se mantiene el manifiesto genérico. Dentro muestra el nombre, logo y color de la empresa (`GET /api/empresas/{code}`).
- **Empresa:** sale del enlace (`?empresa=…`) o de la última usada; nunca se elige otra. Si llega el enlace de otra empresa con una sesión abierta, se mantiene la sesión y se avisa.
- **Instalaciones anteriores sin empresa:** la pantalla permite pegar el enlace completo recibido para abrir el ingreso dentro de la app, sin borrar cookies ni datos. Solo admite enlaces del mismo origen y ruta; la empresa se valida con el servidor. No hace falta reinstalar para recuperarlas.
- **Primer ingreso:** con el PIN temporal que entregó la administradora; la app pide definir un PIN propio antes de mostrar el QR. Lo mismo tras un restablecimiento.
- **Aviso de privacidad:** después del PIN, si no aceptó la versión vigente del aviso de su empresa (`avisoPendiente` en el perfil), la app lo muestra antes del QR o del «Marcar» y espera el «Entendido». Si la empresa publica otra versión, lo vuelve a mostrar. El enlace **«Privacidad»** al pie de la credencial lo deja releer cuando quiera.
- **Datos personales:** no se guardan en el dispositivo; el perfil se pide a `GET /api/yo` en cada apertura.
- **Estados:** al abrir o volver a primer plano muestra «Actualizando tu credencial…» hasta validar con el servidor. Sin conexión: ni QR ni datos personales, con reintentos espaciados (5, 10, 20, 30 s). En segundo plano no pide tokens ni deja un QR en pantalla.
- **QR:** el servidor indica cuándo renovarlo (`renovarEnSegundos`); si el siguiente no llega a tiempo, se oculta.
- **Su asistencia (transparencia):** bajo la credencial, la línea de hoy («Hoy: Entrada 08:03 · Salida 13:05») y los avisos (aún no marca la entrada, le falta la salida, ayer quedó sin salida). **«Ver mis marcaciones»** abre el mes con sus totales y cada día (atraso, ausencia, permiso, feriado) con sus marcas, también las corregidas por RR. HH. con el motivo. Ve **exactamente lo que ve RR. HH.**: el servidor lo calcula con la misma función que las novedades de nómina. El mes en curso y los 2 anteriores. Se actualiza al abrir la app, al marcar y al volver a ella; en segundo plano se borra de la pantalla, igual que el QR.
- **Salir sin conexión:** borra lo local de inmediato y completa el cierre en el servidor al recuperar conexión, antes de restaurar el acceso.
- **Caché HTTP:** API `no-store`; páginas, JS, CSS, imágenes y manifest `no-cache` (se revalidan).
- **Versión:** al pie (`v·3e43170 · app ac16e2`): la del servidor y la del código que usa el teléfono. Si el teléfono quedó con código viejo, agrega «(se está actualizando)» y busca la versión nueva.
- **Service worker (`sw.js`):** guarda solo la interfaz genérica del empleado (lista fija en `ServiceWorkerResource`); la API, el validador y el panel siempre van a la red. Su `VERSION` es la huella de esos archivos, así cada cambio llega solo.
- **Manifiesto e instalación:** las variantes por empresa van siempre a la red con `Cache-Control: no-store`; no entran a la caché compartida del service worker. Se conservan el `id` y el `scope` originales de MarcaQR y el mismo registro de `sw.js`. El script de selección sí forma parte del paquete versionado para que llegue con las actualizaciones automáticas. Un icono existente puede seguir abriendo la URL anterior: tras recuperar el enlace, se recuerda la empresa dentro de la app.
- **Actualización automática:** la versión nueva se descarga en segundo plano y se aplica sola en un momento seguro: al abrir o volver a la app («Actualizando tu credencial…»), en el ingreso o al pasar a segundo plano. Nunca mientras se muestra el QR ni con un PIN a medio escribir. Si al abrir la app ya hay una versión descargada esperando, se aplica antes de mostrar nada. La descarga va de a 4 archivos y reintenta los `429`, `5xx` y cortes de red pasajeros (un proxy con límite de peticiones rechazaba la descarga en ráfaga).
- **Despliegues:** compatibles con la versión anterior del frontend, porque durante un rato conviven teléfonos con ambas. Si hay que romper la API, en dos despliegues.

### Instalar MarcaQR en el teléfono

| Teléfono | Cómo |
|---|---|
| Android con Google (Chrome) | Abrir el enlace de la empresa → botón **Instalar MarcaQR** (o menú ⋮ → *Instalar aplicación*). Queda con icono y nombre propios |
| Android sin servicios de Google (Huawei, LeaOS…) | Menú del navegador → *Añadir a pantalla de inicio*. Es un acceso directo: abre en el navegador |
| iPhone | Solo desde **Safari**: *Compartir* → *Agregar a inicio*. La app muestra esta ayuda una vez (se puede descartar) |

Instalarla es opcional: en el navegador funciona igual.

## Soporte

**Después de un despliegue la app sigue en la versión anterior** (el pie dice «(se está actualizando)»). El teléfono descarga la versión nueva en segundo plano y la aplica en un momento seguro: al volver a abrir la app, o al dejarla en segundo plano (nunca con un QR en pantalla). La descarga va de a 4 archivos y reintenta los `429` y `5xx` pasajeros. Si persiste, revisar en el inspector del navegador la consola del service worker (`MarcaQR: no se pudo descargar …` dice qué archivo falla) y que el proxy no limite los archivos estáticos (ver el `limit_req` del nginx del borde).

**Un teléfono quedó atascado** (no se actualiza, pantalla en blanco): en ese teléfono, ajustes del sitio → *Borrar datos*, y volver a abrir el enlace de la empresa. El empleado solo tendrá que ingresar de nuevo. En una empresa en **modo escritorio**, borrar los datos borra también la cookie del celular registrado: además hay que liberar su celular (siguiente punto).

**El empleado cambió o perdió su celular** (modo escritorio; al ingresar ve «Este celular no está registrado»). En el panel, pestaña Empleados, alguien con rol soporte o administración pulsa **Liberar celular** en su fila. Su sesión en el celular anterior se cierra al instante y el próximo celular con el que ingrese queda registrado.

**Muchos teléfonos atascados por un service worker defectuoso** (procedimiento correctivo): desplegar con `ASISTENCIA_PWA_SERVICE_WORKER=false`. Cada teléfono, al abrir la app, recibe un `sw.js` que borra la caché de MarcaQR y se desinstala; desde la siguiente apertura todo viene de la red. La sesión del empleado se conserva (está en la cookie, no en la caché). Corregido el problema, volver a `true`. La variable queda en el `deployment.yaml` con `true` para que el interruptor esté a la vista.

**Alta de una empresa nueva** (operador). Desde tu equipo, con tu llave de operador en una variable para no dejarla en el historial:

```bash
read -rs LLAVE_OPERADOR   # pega la llave y Enter (no se muestra)
API=https://p20.nebulosa-ruffe.ts.net/asistencia/api/operator

# 1. Empresa (el código es el ?empresa= del enlace de los empleados)
curl -s -H "X-Operator-Key: $LLAVE_OPERADOR" -H 'Content-Type: application/json' \
  -d '{"code":"vmdental","name":"VM Dental","primaryColor":"#0043BD"}' "$API/companies"

# 2. Tablet: la respuesta trae la llave UNA sola vez → configúrala en validador.html de esa tablet
curl -s -H "X-Operator-Key: $LLAVE_OPERADOR" -H 'Content-Type: application/json' \
  -d '{"name":"Tablet entrada"}' "$API/companies/vmdental/devices"

# 3. Administradora (p. ej. la contadora): la respuesta trae su enlace de activación (48 h).
#    Envíaselo por un canal de confianza; ella define su contraseña y entra a panel.html
curl -s -H "X-Operator-Key: $LLAVE_OPERADOR" -H 'Content-Type: application/json' \
  -d '{"name":"Ana Contadora","email":"contadora@vmdental.com"}' "$API/companies/vmdental/administrators"

# Olvidó la contraseña o venció el enlace: uno nuevo (anula los anteriores) · desactivarla
curl -s -X POST -H "X-Operator-Key: $LLAVE_OPERADOR" "$API/administrators/5/access-link"
curl -s -X POST -H "X-Operator-Key: $LLAVE_OPERADOR" "$API/administrators/5/deactivate"

# Ver tablets · desactivar una perdida (su llave deja de servir al instante)
curl -s -H "X-Operator-Key: $LLAVE_OPERADOR" "$API/companies/vmdental/devices"
curl -s -X POST -H "X-Operator-Key: $LLAVE_OPERADOR" "$API/devices/7/deactivate"

# Modo escritorio (en lugar de la tablet). Lo normal es que la ADMIN lo active en el panel
# (pestaña Configuración, eligiendo la oficina en el mapa); esto es para soporte. DELETE vuelve al modo tablet.
curl -s -X PUT -H "X-Operator-Key: $LLAVE_OPERADOR" -H 'Content-Type: application/json' \
  -d '{"latitude":-2.170998,"longitude":-79.922359,"radiusM":150}' "$API/companies/vmdental/desk-settings"
```

**Crear o rotar la llave del operador** (en el servidor): generar una llave, guardarla en tu gestor de contraseñas y poner solo su huella en el Secret; luego reiniciar el pod (`kubectl rollout restart deployment/asistencia-app`):

```bash
LLAVE=$(openssl rand -hex 32); echo "$LLAVE"          # guárdala en tu gestor y limpia la pantalla
HUELLA=$(printf %s "$LLAVE" | sha256sum | cut -d' ' -f1)   # en macOS: shasum -a 256
sudo k3s kubectl -n asistencia create secret generic asistencia-operador \
  --from-literal=ASISTENCIA_OPERATOR_KEY_HASH="$HUELLA" --dry-run=client -o yaml | sudo k3s kubectl apply -f -
```

En desarrollo la llave es `operador-llave-desarrollo` (pública, solo `%dev`).

**Empleados** (alta, PIN olvidado, teléfono perdido, baja): desde el panel, pestaña **Empleados**. *Restablecer PIN* genera uno temporal y cierra la sesión del celular; *Dar de baja* impide ingresar y marcar. Solo como último recurso, por SQL (revocar sesiones):

```sql
UPDATE employee_session SET revoked_at = now(), revoke_reason = 'ADMIN'
WHERE revoked_at IS NULL
  AND employee_id = (SELECT e.id FROM empleado e JOIN company c ON c.id = e.company_id
                     WHERE c.code = 'demo' AND e.codigo = '0142');
```

En el lab (con el código de su empresa en lugar de `demo`), cada sentencia se ejecuta con `sudo k3s kubectl -n asistencia exec -it asistencia-postgres-0 -- psql -U asistencia -d asistencia -c "…"`.

## Estructura del proyecto

```
src/main/resources/db
├── migration/          V1: el esquema completo, por secciones, y la plantilla de feriados. Va a todos los ambientes
└── demo/               V1.1: empresa demo con su sede, empleados y tablet. Solo %dev y %test

src/test/resources/db/test   V1.2: empresa "beta" y los empleados que usa cada prueba. Solo %test

src/main/resources/META-INF/resources   ← páginas estáticas, servidas por el mismo Quarkus
├── index.html          app del empleado, MarcaQR (login, Mi QR o «Marcar», teletrabajo)
├── escritorio.html     la PC del empleado: muestra el QR que escanea su celular
├── validador.html      quiosco de la tablet
├── panel.html          panel de la administradora (asistencia, empleados, administradoras, configuración, historial)
├── activar.html        definir la contraseña con el enlace de acceso
├── css/estilos.css     tokens y componentes (un solo color de acento)
├── js/                 módulos ES con MVP: shared/ y una carpeta por pantalla (ver ARQUITECTURA.md §10);
│                       shared/etiquetas.js: los nombres que el panel y la app muestran igual
└── vendor/             qrcode-generator y qr-scanner (MIT), copiados sin CDN

src/main/java/com/asistencia
├── shared                       genérico, sin nada de asistencia
│   ├── domain/error/            DomainException, ErrorCode, ErrorCategory
│   └── infrastructure
│       ├── rest/                ApiError, DomainExceptionMapper, ClientIp, SecureCookies
│       └── security/            Bcrypt, Fingerprints (SHA-256), RandomSecrets
├── core                         lo que usan todos los modos
│   ├── domain
│   │   ├── error/               CoreError
│   │   ├── model/               Company, Employee, EmployeeSession, QrToken, Punch, LastPunch, OfficeSite,
│   │   │                        RemoteWorkPeriod, CompanyRules, WorkSchedule, AuditEntry, Administrator,
│   │   │                        EmploymentHistory, Holiday, LeaveRequest, PunchCorrection, DayStatus…
│   │   └── service/             SiteLocator (en qué sede cayó una marca), WorkdayAssembler, DayClassifier
│   │                            (el estado de un día) y AttendanceSummarizer (el detalle y los totales)
│   ├── application
│   │   ├── AttendanceRules      vigencias del QR, zona horaria y pausa de jornada (lo técnico)
│   │   ├── CompanyRulesProvider las reglas de cada empresa, o las del despliegue si no guardó las suyas
│   │   ├── port/in/  port/out/  casos de uso y repositorios (interfaces)
│   │   └── service/             implementación de los casos de uso
│   └── infrastructure
│       ├── config/              AttendanceConfig, productores de las reglas y del Clock
│       ├── in/rest/             recursos REST, sesiones, panel, operador
│       └── out/                 persistence/ (JPA y Panache) · security/ (SecretProtectorAdapter)
└── mode
    ├── tablet                   tablets, latido, validación de red
    │   ├── domain/              Device, NetworkPolicy, TabletError
    │   ├── application/         TabletRules, casos de uso de QR, latido, validar y equipos
    │   └── infrastructure/      DeviceResource, QrTokenResource, TabletOperatorResource, DeviceEntity…
    └── desk                     modo escritorio: sesión y QR de la PC, celular registrado, marcar con ubicación
        ├── domain/              MobileDevice, DeskError
        ├── application/         casos de uso de la PC, del celular registrado y de la marcación
        └── infrastructure/      DeskEmployeeResource, DeskPunchResource, MobileDevicesResource…
```

**Migraciones:** desde la v1.0.0 **nunca se edita una migración aplicada; todo cambio de base es una migración nueva** (`V2__…`, `V3__…`). El porqué, en [`ARQUITECTURA.md`](ARQUITECTURA.md) §13.

## Convenciones

- **Ramas:** `main` protegida; todo cambio entra por rama y PR (`feat/…`, `fix/…`, `docs/…`).
- **Commits:** [Conventional Commits](https://www.conventionalcommits.org/) en español: `feat:`, `fix:`, `docs:`, `chore:`.
- **Idioma del código:** paquetes y clases (incluidos records, enums e interfaces) en inglés. Métodos, variables y nombres de pruebas en español, como el negocio; en `shared` todo va en inglés porque es genérico. No se renombran el contrato público (rutas, cabeceras, campos JSON y códigos `motivo`, ni los valores `ENTRADA`/`SALIDA`), la configuración (`asistencia.*`) ni las tablas y columnas. También en español: textos para el usuario, comentarios, documentación y commits. Excepción: lo nuevo de la API del operador (`/api/operator`, `X-Operator-Key`) ya nació en inglés.
- **Frontend:** rutas relativas siempre (`api/qr/token`, no `/api/qr/token`), para funcionar con o sin prefijo.

## Hoja de ruta

- [x] Dominio y casos de uso (hexagonal)
- [x] Persistencia, seguridad y configuración
- [x] API REST con sesión, latido y validación
- [x] OpenAPI y Swagger UI
- [x] Páginas: Mi QR, login, validador, panel y activación
- [x] Imagen y pipeline (GitHub Actions → ghcr.io)
- [x] Despliegue en K3s con ArgoCD
- [x] Migraciones con Flyway
- [x] Concurrencia e integridad de marcaciones (bloqueos, intervalo mínimo, empleado activo)
- [x] Panel protegido: administradoras con enlace de activación, sesión y reporte de su empresa
- [x] Arquitectura en zonas (`shared` / `core` / `mode`) verificada con ArchUnit; frontend con MVP y pruebas con node:test
- [x] Roles del panel (lectura, soporte, administración) y gestión de administradoras
- [x] Modo escritorio: configuración por empresa con mapa (Leaflet + OpenStreetMap)
- [x] Modo escritorio: sesiones por canal y página de la PC (`escritorio.html`)
- [x] Modo escritorio: celular registrado y «Liberar celular» en el panel
- [x] Modo escritorio: marcación desde el celular con ubicación y foto
- [x] Modo escritorio: reporte con origen, «fuera de zona», precisión y mapa (OpenStreetMap)
- [x] Sedes: varias oficinas por empresa, administradas en el panel con su mapa; cada empleado y tablet con la suya; «otra sede» en el reporte
- [x] Forma de marcar por empleado (tablet o PC); la de la empresa es la de los empleados nuevos
- [x] Teletrabajo por fechas (solo ADMIN, sin motivo; con tablet se marca desde la app con foto y ubicación)
- [x] Reglas de marcación por empresa en el panel (intervalo, jornada máxima, fuera de zona, red de la tablet), con bitácora de auditoría de solo agregar
- [x] Auditar todas las acciones del panel y del operador, con prueba de cobertura e historial con filtros
- [ ] Mostrar el código de empleado en el panel y el CSV
- [x] Horario de la empresa por versiones (desde hoy o después) y atrasos calculados en el backend; empleados sin control de horario
- [x] «Sin marcar» del día y resumen por período para la nómina (CSV)
- [x] Períodos laborales (ingreso, baja y reingreso con fecha), feriados por empresa (con la lista nacional del operador) y permisos
- [x] Clasificador de días y novedades de nómina con columnas que suman (asistió + justificados + ausencias + pendiente)
- [x] Corrección de marcaciones: marca manual y anulación con motivo, regla de autocorrección
- [x] Marcaciones crudas en pantalla y CSV (sin coordenadas); «Marcas del día» y CSV del día sin mapa
- [x] App del empleado: línea de hoy, avisos y «Ver mis marcaciones», con el mismo cálculo que RR. HH.
- [ ] Horas extras, almuerzo y turnos nocturnos (en espera de cómo calcula el cliente; ver `asistencia-mejoras.md` punto 17)
- [ ] Solicitudes desde la app (el empleado pide un permiso o una corrección y su jefe aprueba): las tablas ya lo soportan
- [x] Pruebas automatizadas de dominio y API
