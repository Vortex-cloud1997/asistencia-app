# MarcaQR

Registro de **entrada y salida** de empleados con un **QR de un solo uso**. Reemplaza al reloj biométrico sin instalar una app de tienda: todo funciona desde el navegador. Sirve a varias empresas, cada una con sus sedes, su horario y sus reglas.

> **Estado:** en desarrollo, aún sin clientes en producción. Lo que falta antes de salir está en [Seguridad](docs/seguridad.md#pendiente-antes-de-producción).

## ¿Qué buscas?

| Quiero… | Ir a |
|---|---|
| Levantarlo en mi máquina | [Arranque rápido](#arranque-rápido) |
| Cambiar una propiedad o una variable de entorno | [Configuración](#configuración) |
| Saber dónde va un cambio de código | [ARQUITECTURA.md](ARQUITECTURA.md) |
| Llamar a la API: rutas, permisos y errores | [docs/api.md](docs/api.md) |
| Dar de alta una empresa o resolver un problema | [docs/operacion.md](docs/operacion.md) |
| Entender la app del celular y cómo se actualiza | [docs/app-empleado.md](docs/app-empleado.md) |
| Saber qué protege el sistema y qué falta | [docs/seguridad.md](docs/seguridad.md) |

## Cómo funciona

Hay dos formas de marcar. **Cada empleado tiene la suya**, así una empresa puede mezclarlas; la de la empresa es solo la forma por defecto para los empleados nuevos.

| Modo | Cómo se marca | Qué se valida |
|---|---|---|
| **Tablet** (`TABLET`) | El celular muestra su QR y la tablet de la entrada lo lee | Que el celular y la tablet estén en la misma red |
| **Escritorio** (`DESK`) | La PC del empleado muestra el QR y su celular lo escanea | La ubicación del celular y que sea su celular registrado |

En los días de **teletrabajo**, quien marca con tablet lo hace desde la app, sin QR. En los dos modos se guarda una foto de respaldo.

```mermaid
sequenceDiagram
    autonumber
    participant T as Tablet (entrada)
    participant C as Celular (empleado)
    participant S as API
    T->>S: latido (cada 60 s, con su llave)
    Note over S: La IP de origen es<br/>"la red de la empresa"
    C->>S: ingreso (código + PIN)
    S-->>C: perfil + cookie de sesión
    loop cada 8 s
        C->>S: pide un QR
        S-->>C: token (vive 15 s) + estado de la red
    end
    C-->>T: muestra el QR en pantalla
    T->>S: valida el token + foto
    Note over S: ¿Vivo y sin usar? ¿Misma red?<br/>¿Empleado activo? ¿Intervalo mínimo?
    S-->>T: nombre, ENTRADA o SALIDA, y hora
```

El servidor vive en la nube y no «ve» la empresa: aprende su IP pública con el **latido** de la tablet. Al pedir el QR la usa para avisar al empleado; al validar, compara con la IP de la tablet **en ese instante**, y esa es la que decide.

### Páginas

Todas cuelgan de `/asistencia/`. `CODIGO` es el código público de la empresa (por ejemplo, `demo`).

| Página | URL | Quién la abre |
|---|---|---|
| App del empleado | `?empresa=CODIGO` | El empleado, en su celular (se instala como MarcaQR) |
| Escritorio | `escritorio.html?empresa=CODIGO` | El empleado, en su PC (modo escritorio) |
| Validador | `validador.html` | La tablet de la entrada (se configura una vez con su llave) |
| Panel | `panel.html` | Las administradoras de la empresa |
| Activar cuenta | `activar.html#token` | Una administradora nueva, desde su enlace |

## Arranque rápido

**Requisitos:** JDK 21 y Docker o Podman corriendo (Dev Services levanta PostgreSQL solo).

```shell
./mvnw quarkus:dev
```

| Qué | Dónde |
|---|---|
| App del empleado | <http://localhost:8080/asistencia/?empresa=demo> |
| Validador | <http://localhost:8080/asistencia/validador.html> |
| Panel | <http://localhost:8080/asistencia/panel.html> |
| Swagger UI (solo en desarrollo) | <http://localhost:8080/asistencia/q/swagger-ui> |
| Salud | <http://localhost:8080/asistencia/q/health> |

La base nace vacía en cada arranque: Flyway crea el esquema y carga los datos demo.

### Datos demo

Solo existen en desarrollo y en las pruebas; la imagen que va al lab y a PROD nunca los aplica.

- **Empresa:** `demo`
- **Empleados:** `0142`, `0107`, `0115`, `0121`, `0133` y `0150`, todos con PIN `1234`
- **Llave de la tablet:** `demo-llave-tablet-cambiar-en-produccion`
- **Llave del operador:** `operador-llave-desarrollo`

El panel no trae una administradora demo: se crea con la llave del operador ([cómo](docs/operacion.md#alta-de-una-empresa)).

### Probar con un celular real

La cámara solo funciona en `localhost` o por HTTPS. Por eso el **validador va en la Mac** y el **celular** abre su credencial por la IP de la Mac: `http://<IP-de-la-Mac>:8080/asistencia/?empresa=demo`.

```shell
ASISTENCIA_VALIDAR_RED=false ./mvnw quarkus:dev -Dquarkus.http.host=0.0.0.0
```

`ASISTENCIA_VALIDAR_RED=false` hace falta porque la Mac se ve como `127.0.0.1` y el celular como `192.168.x.x`: serían redes distintas.

## Pruebas

```shell
./mvnw verify   # backend: dominio, API con PostgreSQL real y reglas de arquitectura
npm test        # frontend: node:test, sin navegador ni dependencias (Node 22)
```

Tras cambiar de rama o renombrar migraciones, usa `./mvnw clean verify`: Maven no borra de `target/` los archivos que ya no existen.

Algunas pruebas cuidan reglas del proyecto, no funciones:

| Prueba | Falla si… |
|---|---|
| `ArchitectureTest` | una zona o capa usa otra que no debe |
| `PermissionCoverageTest` | un endpoint del panel no declara su permiso |
| `AuditCoverageTest` | una escritura del panel o del operador no se audita ni dice por qué |
| `CompanyIsolationTest` | los datos de una empresa se ven o se mezclan con los de otra |
| `MyAttendanceTest` | el empleado ve números distintos a los de RR. HH. |
| `service-worker.test.js` | la app del empleado importa un módulo que no se guarda en caché |

## Configuración

Toda propiedad se puede cambiar con una variable de entorno: en mayúsculas, con `.` y `-` como `_`. Así, `asistencia.validar-red` es `ASISTENCIA_VALIDAR_RED`.

### Lo que cada despliegue debe revisar

| Propiedad | Por defecto | Para qué |
|---|---|---|
| `asistencia.public-url` | — | Base de los enlaces de activación, p. ej. `https://dominio/asistencia`. Sin ella salen relativos |
| `asistencia.operator.key-hash` | — | Huella SHA-256 de la llave del operador, desde un Secret. **Sin ella, `/api/operator` queda cerrado** |
| `asistencia.zona-horaria` | `America/Guayaquil` | Dónde empieza y termina «hoy» |
| `quarkus.http.root-path` | `/asistencia` | Prefijo de todas las rutas |
| `asistencia.pwa.service-worker` | `true` | `false` = [procedimiento correctivo](docs/operacion.md#muchos-teléfonos-atascados) |

La conexión a la base usa las variables estándar `QUARKUS_DATASOURCE_*`.

### Reglas de cada empresa

Son solo el **valor inicial**: cada empresa usa las suyas en cuanto su ADMIN las guarda en el panel.

| Propiedad | Por defecto | Para qué |
|---|---|---|
| `asistencia.validar-red` | `true` | La tablet compara la red del celular con la suya (`false` = modo demo) |
| `asistencia.intervalo-minimo-marcacion` | `60s` | Tiempo mínimo entre dos marcas de la misma persona (10 s a 30 min) |
| `asistencia.duracion-maxima-jornada` | `16h` | Una ENTRADA más antigua ya no se cierra con SALIDA: se asume que olvidó salir (2 a 24 h). Debe superar el turno más largo |
| `asistencia.ubicacion.fuera-de-zona` | `REGISTRAR` | Lejos de la oficina o sin ubicación: registrar con aviso, o `RECHAZAR` |
| `asistencia.privacidad.dias-fotos` | `90` | Días que se guardan fotos y coordenadas (30 a 365) |

### Ajustes técnicos

Rara vez se tocan.

| Propiedad | Por defecto | Para qué |
|---|---|---|
| `asistencia.vigencia-token` | `15s` | Cuánto vive un QR. Debe superar a `renovacion-qr` en 5 s o más; si no, la app no arranca |
| `asistencia.renovacion-qr` | `8s` | Cada cuánto el celular pide un QR nuevo |
| `asistencia.renovacion-fuera-de-red` | `5s` | Cada cuánto revisa de nuevo fuera de la red |
| `asistencia.ventana-latido` | `3m` | Hasta cuándo un latido cuenta como reciente |
| `asistencia.pausa-maxima-jornada` | `4h` | Una pausa más larga empieza otra jornada; una más corta (almuerzo) la continúa |
| `asistencia.privacidad.borrado-cron` | `0 0 2 * * ?` | Cuándo se borran las fotos y ubicaciones vencidas (formato de Quartz) |
| `asistencia.sesion.inactividad` | `360h` | Vencimiento de la sesión del celular (15 días sin uso) |
| `asistencia.sesion.inactividad-escritorio` | `8h` | Vencimiento de la sesión de la PC |
| `asistencia.sesion.renovar-cada` | `1h` | Cada cuánto se anota la actividad del empleado |
| `asistencia.sesion.cookie-segura` | `true` | Cookie solo por HTTPS (`false` en desarrollo) |
| `asistencia.login.max-fallos-cuenta` | `5` | Intentos fallidos por cuenta dentro de la ventana |
| `asistencia.login.max-fallos-ip` | `20` | Intentos fallidos por IP dentro de la ventana |
| `asistencia.login.ventana` | `15m` | Ventana del límite de intentos |
| `asistencia.admin.inactivity` | `8h` | Vencimiento de la sesión del panel |
| `asistencia.admin.renew-every` | `5m` | Cada cuánto se anota la actividad del panel |
| `asistencia.admin.link-validity` | `48h` | Vigencia de un enlace de acceso |

`quarkus.flyway.locations` **no** se puede cambiar con una variable: se fija al compilar ([por qué](ARQUITECTURA.md#13-migraciones-de-la-base)).

## Tecnologías

Java 21 · Quarkus 4 (REST, Hibernate ORM con Panache, Flyway, Scheduler) · PostgreSQL 17 · JavaScript sin framework ni bundler. Las versiones exactas están en `pom.xml`.

Despliegue: GitHub Actions publica la imagen en `ghcr.io` y abre un PR en `asistencia-k8s`; al aprobarlo, ArgoCD la despliega en el lab.

## Convenciones

- **Ramas:** `main` está protegida; todo cambio entra por rama y PR (`feat/…`, `fix/…`, `refactor/…`, `docs/…`).
- **Commits:** [Conventional Commits](https://www.conventionalcommits.org/) en español.
- **Base de datos:** desde la v1.0.0 **nunca se edita una migración aplicada; todo cambio de base es una migración nueva**.
- **Nombres, idioma y lista para cada PR:** [ARQUITECTURA.md](ARQUITECTURA.md#8-nombres-e-idioma).

## Lo que sigue

- [ ] Horas extras, almuerzo y turnos nocturnos (en espera de cómo los calcula el cliente)
- [ ] Solicitudes desde la app: el empleado pide un permiso o una corrección y su jefe aprueba (las tablas ya lo soportan)
- [ ] Mostrar el código de empleado en el panel y el CSV
- [ ] Carga masiva de empleados desde Excel (en espera de un ejemplo real)

Lo ya hecho está en el historial de PR.
