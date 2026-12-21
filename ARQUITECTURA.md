# Arquitectura y buenas prácticas

Guía para decidir **dónde va cada cosa**. Las reglas de dependencias no dependen de la buena memoria:
las comprueba `ArchitectureTest` (ArchUnit) en cada build. Para levantar el proyecto, ver el [README](README.md).

| Pregunta | Sección |
|---|---|
| ¿Dónde pongo este código? | [4](#4-dónde-va-esto-decisión-rápida) |
| ¿Cómo lo nombro? | [8](#8-nombres-e-idioma) |
| ¿Qué reviso antes del PR? | [9](#9-lista-para-cada-pr) |
| ¿Cómo funciona el frontend? | [10](#10-frontend-mvp-sin-framework) |
| ¿Cómo cambio la base? | [13](#13-migraciones-de-la-base) |

## 1. La idea en una analogía

Un edificio con tres pisos:

- **`shared`** es el **cimiento**: tuberías, cables, cerraduras. Sirve para cualquier edificio y no
  sabe quién vive arriba.
- **`core`** es la **estructura** del edificio de asistencia: empresas, empleados, sesiones, QR,
  marcaciones, administradoras y reportes. La usan todos los departamentos.
- **`mode/*`** son los **departamentos**: cada forma de marcar (tablet, escritorio) vive en el suyo.
  Se puede quitar un departamento sin que se caiga el edificio.

## 2. Zonas y reglas de dependencia

```
   mode.tablet ─┐
                ├──▶ core ──▶ shared
   mode.desk  ──┘
```

| Zona | Puede usar | Nunca usa |
|---|---|---|
| `shared` | Java y frameworks | `core`, `mode` |
| `core` | `shared` | `mode` |
| `mode.tablet` | `core`, `shared` | `mode.desk` |
| `mode.desk` | `core`, `shared` | `mode.tablet` |

**Por qué importa:** el producto se entrega por partes (por ejemplo, una copia con licencia que solo
lleva `shared` + `core` + `mode/desk`). Si las fronteras se respetan, separar es borrar una carpeta.

**Cuando el núcleo necesita algo de un modo** (inversión de dependencias): el núcleo declara un puerto de
salida y trae una implementación por defecto marcada con `@DefaultBean`; el modo pone la suya y Quarkus
la prefiere. Ejemplo: al ingresar desde el celular, `LoginService` llama a `MobileDeviceGuard`. En `core`,
`NoMobileDeviceGuard` no exige nada; en `mode.desk`, `RegisteredPhoneGuard` exige el celular registrado.
Si se borra `mode/desk`, el ingreso sigue funcionando sin celular registrado.

## 3. Capas hexagonales (dentro de cada zona)

```
  infrastructure ──▶ application ──▶ domain
   (adaptadores)      (casos de uso)   (reglas del negocio)
```

| Capa | Qué contiene | Reglas |
|---|---|---|
| `domain/model` | Entidades y objetos de valor (`Employee`, `QrToken`, `LastPunch`) | **Java puro**: sin `jakarta`, Quarkus, Hibernate ni Vert.x. Las reglas del negocio viven aquí como métodos (`QrToken.usar()`, `Employee.exigirActivo()`) |
| `domain/service` | Reglas que no pertenecen a una sola entidad (`WorkdayAssembler`, `DayClassifier`, `AttendanceSummarizer`) | Java puro |
| `domain/error` | El enum de errores de la zona (`CoreError`, `TabletError`) | Implementa `ErrorCode` de `shared` |
| `application/port/in` | Un caso de uso = una interfaz (`LoginUseCase`), con sus records de entrada y salida | Sin anotaciones de OpenAPI ni de JAX-RS |
| `application/port/out` | Lo que el caso de uso necesita del mundo (`EmployeeRepository`, `SecretProtector`) | Interfaces, en el idioma del negocio |
| `application/service` | La implementación de cada caso de uso | Solo habla con puertos. Concesión pragmática: `@ApplicationScoped` y `@Transactional` (estándares Jakarta) |
| `application/*Rules` | Parámetros técnicos ya validados (`AttendanceRules`, `SessionRules`, `TabletRules`) | Records inmutables |
| `infrastructure/in/rest` | Recursos REST, filtros, cookies | Traducen HTTP ↔ caso de uso. Nada de reglas de negocio aquí |
| `infrastructure/out/persistence` | Entidades JPA (`*Entity`) y repositorios Panache (`*RepositoryJpa`) | `EmployeeEntity` ≠ `Employee`: el adaptador traduce |
| `infrastructure/out/security` | Adaptadores de seguridad (`SecretProtectorAdapter`) | Delegan en las utilidades de `shared` |
| `infrastructure/config` | `@ConfigMapping` y productores CDI de las `*Rules` | |

**Concurrencia.** Al validar se bloquean la fila del token y la del empleado hasta el fin de la transacción
(bloqueo pesimista): un token no se usa dos veces y las marcas de una persona se procesan en orden. La hora
se toma después del bloqueo.

## 4. ¿Dónde va esto? (decisión rápida)

1. **¿Sirve en cualquier proyecto, sin hablar de asistencia?** (hash, cookies seguras, IP del cliente,
   formato de errores) → `shared`.
2. **¿Lo usan todos los modos de marcar?** (empleados, sesiones, QR, marcaciones, reporte) → `core`.
3. **¿Solo existe en una forma de marcar?** (tablets, latido, red; o ubicación del escritorio) → `mode/<modo>`.
4. Dentro de la zona: **¿es una regla del negocio?** → `domain`. **¿Orquesta pasos?** → `application/service`.
   **¿Habla con HTTP, la base o una librería?** → `infrastructure`.

**Cuándo NO hacer algo genérico:** si hoy lo usa un solo lugar y "generalizarlo" obliga a inventar
parámetros que nadie pide. Se lleva a `shared` cuando aparece el segundo uso real (la regla de tres,
con dos ya basta si el código es idéntico).

## 5. Errores

- Cada zona tiene **su propio enum** que implementa `ErrorCode`: nombre estable (viaja como `motivo`),
  **categoría** y mensaje para el usuario.
- El dominio dice **qué pasó** (`NOT_FOUND`, `CONFLICT`…), no el código HTTP. `DomainExceptionMapper`
  (en `shared`) decide el HTTP según la categoría.
- Se lanza siempre `new DomainException(CoreError.X)` o `new DomainException(TabletError.X)`.
- **No se renombra** un código existente: el frontend decide por él.

| Categoría | HTTP |
|---|---|
| `INVALID_INPUT` | 400 |
| `UNAUTHENTICATED` | 401 |
| `FORBIDDEN` | 403 |
| `NOT_FOUND` | 404 |
| `CONFLICT` | 409 |
| `UNPROCESSABLE` | 422 |
| `TOO_MANY_REQUESTS` | 429 |

## 6. Configuración

- Las propiedades siguen bajo `asistencia.*` (y las variables `ASISTENCIA_*`): **nunca se renombran**,
  porque los despliegues dependen de ellas.
- Cada zona recibe sus reglas como un record (`AttendanceRules`, `TabletRules`) producido en su
  `infrastructure/config`. Los servicios nunca leen la configuración directamente.
- **Propiedades = lo técnico de la plataforma** (QR, latido, sesiones, login, zona horaria, Flyway).
  **Base de datos = las reglas de negocio de cada empresa**, que cambia su ADMIN en el panel:
  - `CompanyRules` (intervalo mínimo, jornada máxima, fuera de zona, validar la red): se piden con
    `CompanyRulesProvider.de(companyId)`. Sin fila, rigen las de las propiedades (`CompanyRulesDefaults`).
  - `WorkSchedule` (horario por versiones con `vigenteDesde`): el pasado se calcula con la versión que
    regía ese día; nunca hacia atrás.
- Pendiente: `AttendanceConfig` (en `core`) todavía declara `ventana-latido` y `renovacion-fuera-de-red`
  de la tablet. Moverlas a un `@ConfigMapping` propio del modo tablet queda para un PR aparte.

## 7. Cómo agregar un modo nuevo

1. Crear `mode/<modo>/{domain,application,infrastructure}`.
2. Su enum de errores en `mode/<modo>/domain/error`.
3. Sus reglas en `mode/<modo>/application/<Modo>Rules` y su productor en `infrastructure/config`.
4. Reutilizar del núcleo: `QrToken`, `LastPunch`, sesiones, repositorios.
5. Agregar sus reglas de frontera en `ArchitectureTest` (que no use otros modos).
6. Si el núcleo debe consultarlo en un flujo común (como el ingreso), implementar el puerto de extensión
   del núcleo (ver §2), nunca un `if` por modo dentro de `core`.

## 8. Nombres e idioma

- **Paquetes y clases:** en inglés.
- **Métodos, variables y pruebas de `core` y `mode`:** en español, como el negocio.
- **`shared`:** todo en inglés (también métodos), porque es genérico y reutilizable fuera del proyecto.
- **Nunca se renombra el contrato público:** rutas, cabeceras, campos JSON, códigos `motivo`,
  propiedades `asistencia.*`, tablas y columnas.
- **También en español:** textos para el usuario, comentarios, documentación y commits.
- **Excepción:** las rutas de la API del operador y del panel ya nacieron en inglés, y así siguen.
- Sufijos: `*UseCase` (puerto de entrada), `*Repository` (puerto de salida), `*Service`
  (caso de uso), `*Resource` (REST), `*Entity` (JPA), `*RepositoryJpa` (adaptador), `*Rules`,
  `*Error` (enum de errores).

## 9. Lista para cada PR

- [ ] `./mvnw verify` pasa (incluye `ArchitectureTest`) y `npm test` pasa (frontend).
- [ ] Lo nuevo está en la zona y la capa correctas (sección 4).
- [ ] Sin reglas de negocio en recursos REST ni en repositorios.
- [ ] Los errores nuevos están en el enum de su zona, con categoría y mensaje.
- [ ] No se renombró nada del contrato público.
- [ ] Un cambio de la base es una migración nueva; ninguna ya aplicada se editó (§13).
- [ ] Cada endpoint nuevo del panel declara su permiso (`@RequiresPermission`) y, si escribe, `@Audited`
      o `@NotAudited(reason)`. Lo verifican `PermissionCoverageTest` y `AuditCoverageTest`.
- [ ] Un cálculo de asistencia nuevo vive en el dominio y lo reutiliza todo el que lo muestra (§11):
      nunca una segunda versión en un servicio, en el panel o en la app.
- [ ] Un módulo nuevo que importe la app del empleado está en `ServiceWorkerResource.ARCHIVOS`.

## 10. Frontend: MVP sin framework

Módulos ES nativos, sin bundler ni dependencias. Cada página separa tres papeles, como en un restaurante:

- **Vista (`view.js`) = el mesero.** Solo el DOM: muestra lo que le dicen y avisa de los eventos
  (`alIngresar`, `alSalir`…). No decide nada ni llama a la API.
- **Modelo (`model.js`) = la despensa.** Estado, `localStorage` y llamadas a la API. No sabe que existe
  una pantalla.
- **Presentador (`presenter.js`) = el jefe de cocina.** Recibe los eventos, le pide al modelo y le dice
  a la vista qué mostrar. Aquí viven las decisiones (y la máquina de estados del empleado).

```
 view.js ──eventos──▶ presenter.js ──pide──▶ model.js ──▶ API
    ▲                      │
    └──── «muestra esto» ──┘
```

`main.js` solo arma las piezas: `new Presenter(new View(), new Model()).iniciar()`.

```
js/
 ├─ shared/      api, dom, almacen (localStorage seguro), tiempo, identidad, pin, qr, ubicacion y
 │               etiquetas (los nombres de permisos, motivos y orígenes: el panel y la app dicen lo mismo)
 ├─ activar/     main · model · view · presenter                ← activar.html, la más simple
 ├─ empleado/    … + pwa · asistencia · manifest                ← index.html (la guarda el service worker)
 ├─ escritorio/  main · model · view · presenter                ← escritorio.html
 ├─ validador/   main · model · view · presenter                ← validador.html
 └─ panel/       … + reporte                                    ← panel.html
```

Reglas:
- **Solo las vistas tocan el DOM**, y el texto siempre con `textContent` (nunca `innerHTML`).
- **Las reglas puras van en funciones sin DOM** (`panel/reporte.js`, `empleado/asistencia.js`,
  `problemaDePin`, `problemaDeContrasena`): se prueban directo.
- **El frontend no calcula asistencia.** Estados, atrasos y totales llegan del servidor; el frontend solo
  los traduce a palabras y los ordena (§11).
- **El presentador recibe sus dependencias** (vista, modelo, reloj, PWA): las pruebas pasan versiones falsas.
- Rutas relativas siempre (`api/qr/token`, no `/api/qr/token`).
- **Service worker:** `ServiceWorkerResource.ARCHIVOS` debe listar todos los módulos que importa
  `js/empleado/main.js`. Lo verifica `service-worker.test.js`.

Pruebas: `npm test` (node:test, Node 22, sin instalar nada) corre `src/test/js/**/*.test.js`.
`apoyo.js` trae `vistaFalsa()`, que registra cada llamada del presentador a la vista.

## 11. Un solo cálculo de asistencia

**La regla:** lo que ve RR. HH. y lo que ve el empleado salen del mismo cálculo. Si hubiera dos versiones
(una para el panel, otra para la app), tarde o temprano dirían cosas distintas, y el empleado reclamaría
por un atraso que en la nómina no existe, o al revés.

**Analogía:** una sola balanza en la bodega. Si el que vende y el que compra pesan en balanzas
distintas, nunca cuadran; con una sola, discuten del producto, no de la balanza.

```
                       ┌─────────────────────────────┐
  horario, feriados,   │ DayClassifier               │   el estado de UN día
  permisos, períodos ─▶│  (NO_APLICA … ASISTIO …     │   (orden fijo de reglas)
  laborales, marcas    │   AUSENTE)                  │
                       └──────────────┬──────────────┘
                                      ▼
                       ┌─────────────────────────────┐
                       │ AttendanceSummarizer        │
                       │  clasificarDias() ──────────┼──▶ detalle día por día + atraso
                       │  resumir() = cuenta sobre ──┘│──▶ totales (novedades de nómina)
                       └──────────────┬──────────────┘
          ┌───────────────────────────┼───────────────────────────┐
          ▼                           ▼                           ▼
   Reporte del día            Novedades de nómina          App del empleado
   (LatenessService)          (AttendanceSummaryService)   (MyAttendanceService)
```

- `DayClassifier.clasificar()` decide el estado de un día. `AttendanceSummarizer.clasificarDias()` lo
  aplica a cada día y calcula el atraso; `resumir()` **cuenta sobre ese detalle**, no lo recalcula.
  El reporte del día, las novedades de nómina y la app del empleado pasan **todos** por
  `clasificarDias()` (el reporte del día, con una lista de un solo día).
- Los servicios solo **buscan los datos** (con las mismas fuentes) y llaman a esas funciones.
- El frontend traduce y ordena; nunca suma ni clasifica.
- `MyAttendanceTest` compara los totales de la app con los de las novedades de nómina, y el atraso de hoy
  con el del reporte del día. `AttendanceSummarizerTest` comprueba que los totales salen del detalle.

## 12. Los datos no se borran ni se editan a escondidas

- **Borrado lógico** en lo que importa para la plata: una marca se **anula** (`marcacion.anulada_por`,
  con su corrección y motivo) y deja de contar en todas las consultas (`WHERE anulada_por IS NULL`, con
  un índice parcial); un permiso se **anula** (`ANULADO`). Una marca olvidada se agrega como **manual**
  (`origen = 'MANUAL'`), siempre con su corrección: la base lo exige con un `CHECK`.
- **Las reglas importantes van dos veces:** en el dominio, con un mensaje claro, y en la base (`CHECK`,
  llaves foráneas compuestas por empresa, índices únicos parciales), como último candado.
- **Auditoría de toda escritura:** cada endpoint de escritura del panel y del operador lleva `@Audited`
  o `@NotAudited(reason)`; el registro real lo hace el caso de uso (puerto `AuditLog`, misma transacción).
  La tabla `audit_log` es de solo agregar: un trigger rechaza `UPDATE`, `DELETE` y `TRUNCATE`, y su
  entidad es `@Immutable`. Las acciones son de cada zona (`CoreAuditAction`, `TabletAuditAction`, `DeskAuditAction`, que
  implementan `AuditAction`). `AuditEntry` rechaza claves que suenen a secreto (pin, llave, enlace,
  token, contraseña…), y las notas de texto libre nunca entran.
- **Lo que se exporta no lleva coordenadas** (LOPDP): solo la sede y si fue fuera de zona.

## 13. Migraciones de la base

**Analogía:** un libro notarial. Lo firmado no se corrige; si algo cambia, se firma una hoja nueva.

- **Desde la v1.0.0 nunca se edita una migración aplicada; todo cambio de base es una migración nueva.**
  Flyway guarda la huella (checksum) de cada archivo aplicado: si uno cambia, la app no arranca en las
  bases que ya lo tenían.
- `V1__esquema_inicial.sql` reúne las 25 migraciones del prototipo. Se juntaron una sola vez, antes de
  que existiera una base de PROD.

| Carpeta | Qué lleva | Dónde se aplica |
|---|---|---|
| `db/migration` | esquema y datos que todo ambiente necesita (feriados) | todos |
| `db/demo` | empresa demo; la llave de su tablet es pública | `%dev`, `%test` |
| `db/test` | semillas de las pruebas | `%test` |

- `quarkus.flyway.locations` se fija al **compilar**: una variable de entorno no lo cambia.
- El lab y PROD usan la misma imagen (perfil `prod`), así que ninguno de los dos recibe datos demo.
