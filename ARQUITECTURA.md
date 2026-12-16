# Arquitectura y buenas prácticas

Guía para decidir **dónde va cada cosa**. Las reglas de dependencias no dependen de la buena memoria:
las comprueba `ArchitectureTest` (ArchUnit) en cada build.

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
| `domain/service` | Reglas que no pertenecen a una sola entidad (`WorkdayAssembler`) | Java puro |
| `domain/error` | El enum de errores de la zona (`CoreError`, `TabletError`) | Implementa `ErrorCode` de `shared` |
| `application/port/in` | Un caso de uso = una interfaz (`LoginUseCase`), con sus records de entrada y salida | Sin anotaciones de OpenAPI ni de JAX-RS |
| `application/port/out` | Lo que el caso de uso necesita del mundo (`EmployeeRepository`, `SecretProtector`) | Interfaces, en el idioma del negocio |
| `application/service` | La implementación de cada caso de uso | Solo habla con puertos. Concesión pragmática: `@ApplicationScoped` y `@Transactional` (estándares Jakarta) |
| `application/*Rules` | Parámetros técnicos ya validados (`AttendanceRules`, `SessionRules`, `TabletRules`) | Records inmutables |
| `infrastructure/in/rest` | Recursos REST, filtros, cookies | Traducen HTTP ↔ caso de uso. Nada de reglas de negocio aquí |
| `infrastructure/out/persistence` | Entidades JPA (`*Entity`) y repositorios Panache (`*RepositoryJpa`) | `EmployeeEntity` ≠ `Employee`: el adaptador traduce |
| `infrastructure/out/security` | Adaptadores de seguridad (`SecretProtectorAdapter`) | Delegan en las utilidades de `shared` |
| `infrastructure/config` | `@ConfigMapping` y productores CDI de las `*Rules` | |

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
- **Todo cambio de configuración de una empresa se audita** con el puerto `AuditLog`, en la misma
  transacción (`AuditEntry`: quién, qué, antes → después). La tabla `audit_log` es de solo agregar: un
  trigger rechaza `UPDATE`, `DELETE` y `TRUNCATE`, y su entidad es `@Immutable`.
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
- Sufijos: `*UseCase` (puerto de entrada), `*Repository` (puerto de salida), `*Service`
  (caso de uso), `*Resource` (REST), `*Entity` (JPA), `*RepositoryJpa` (adaptador), `*Rules`,
  `*Error` (enum de errores).

## 9. Lista para cada PR

- [ ] `./mvnw verify` pasa (incluye `ArchitectureTest`) y `npm test` pasa (frontend).
- [ ] Lo nuevo está en la zona y la capa correctas (sección 4).
- [ ] Sin reglas de negocio en recursos REST ni en repositorios.
- [ ] Los errores nuevos están en el enum de su zona, con categoría y mensaje.
- [ ] No se renombró nada del contrato público.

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
 ├─ shared/      api.js, tiempo.js, dom.js (porId, crear, mostrarSolo, aviso), almacen.js (localStorage seguro)
 ├─ activar/     main · model · view · presenter          ← la plantilla más simple
 ├─ empleado/    main · model · view · presenter · pwa    ← index.html (la guarda el service worker)
 ├─ validador/   main · model · view · presenter          ← validador.html
 └─ panel/       main · model · view · presenter · reporte ← panel.html
```

Reglas:
- **Solo las vistas tocan el DOM**, y el texto siempre con `textContent` (nunca `innerHTML`).
- **Las reglas puras van en funciones sin DOM** (`panel/reporte.js`, `problemaDePin`,
  `problemaDeContrasena`): se prueban directo.
- **El presentador recibe sus dependencias** (vista, modelo, reloj, PWA): las pruebas pasan versiones falsas.
- Rutas relativas siempre (`api/qr/token`, no `/api/qr/token`).
- **Service worker:** `ServiceWorkerResource.ARCHIVOS` debe listar todos los módulos que importa
  `js/empleado/main.js`. Lo verifica `service-worker.test.js`.

Pruebas: `npm test` (node:test, Node 22, sin instalar nada) corre `src/test/js/**/*.test.js`.
`apoyo.js` trae `vistaFalsa()`, que registra cada llamada del presentador a la vista.
