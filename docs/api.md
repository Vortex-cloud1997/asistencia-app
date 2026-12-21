# API

Volver al [README](../README.md).

El detalle de cada ruta (campos, ejemplos y respuestas) está en **Swagger UI**, en desarrollo: <http://localhost:8080/asistencia/q/swagger-ui>. Aquí está lo que Swagger no muestra bien: el mapa completo, los permisos, los errores y un recorrido con `curl`.

- [Quién llama y cómo se identifica](#quién-llama-y-cómo-se-identifica)
- [Rutas](#rutas)
- [Roles del panel](#roles-del-panel)
- [Errores](#errores)
- [Probar con curl](#probar-con-curl)

## Quién llama y cómo se identifica

| Quién | Rutas | Se identifica con |
|---|---|---|
| Celular del empleado | `/api/…` | Cookie `sesion` (y `dispositivo`, en el modo escritorio) |
| PC del empleado | `/api/escritorio/…` | Cookie `sesion_pc` |
| Tablet | `/api/latido`, `/api/validar`, `/api/equipo` | Cabecera `X-Llave-Equipo` |
| Administradora | `/api/admin/…` | Cookie `admin_session` + el permiso de su rol |
| Operador | `/api/operator/…` | Cabecera `X-Operator-Key` |

La empresa **nunca** se envía: sale de la sesión o de la llave. Las excepciones son el ingreso del empleado, la identidad pública y las rutas del operador.

## Rutas

### Celular del empleado

| Ruta | Qué hace |
|---|---|
| `GET /api/empresas/{code}` | Pública: nombre, logo, color y forma de marcar de la empresa |
| `GET /api/version` | Pública: versión del servidor (SHA corto) y de la app del empleado |
| `POST /api/login` · `/salir` | Ingresar y salir. En el modo escritorio, el primer ingreso registra el celular |
| `GET /api/yo` | Perfil y empresa (no renueva la sesión) |
| `POST /api/pin` | Definir el PIN propio (solo con uno temporal) |
| `GET /api/privacidad` · `POST /api/privacidad/aceptar` | Leer el aviso de privacidad y aceptarlo |
| `POST /api/qr/token` | Pedir un QR (modo tablet) |
| `POST /api/marcar` | Marcar escaneando el QR de la PC (modo escritorio) |
| `POST /api/teletrabajo/marcar` | Marcar sin QR en un día de teletrabajo (quien marca con tablet) |
| `GET /api/mi-asistencia?mes=AAAA-MM` | Su mes, con el mismo cálculo que RR. HH. |
| `GET /api/mi-asistencia/hoy` | Su día y sus avisos: `FALTA_ENTRADA`, `FALTA_SALIDA`, `AYER_SIN_SALIDA` |

`estadoRed`, en la respuesta de `POST /api/qr/token`:

| Valor | Significa | El celular muestra |
|---|---|---|
| `EN_RED` | Coincide con el último latido de la tablet | QR, aviso verde |
| `FUERA_DE_RED` | Hay un latido reciente y no coincide | Pantalla naranja, sin QR (`token` = `null`) |
| `SIN_REFERENCIA` | No hay un latido reciente (tablet apagada) | QR; decide la validación |

### PC del empleado y tablet

| Ruta | Qué hace |
|---|---|
| `POST /api/escritorio/login` · `/salir` | Ingresar y salir en la PC (no afecta a la sesión del celular) |
| `GET /api/escritorio/yo` | Perfil y empresa |
| `POST /api/escritorio/pin` | Definir el PIN propio |
| `POST /api/escritorio/qr` | Pedir el QR que escanea el celular |
| `GET /api/equipo` | De qué empresa y sede es la tablet |
| `POST /api/latido` | Latido, cada 60 s: anota la IP de la empresa |
| `POST /api/validar` | Validar un QR y registrar la marcación |

### Panel (`/api/admin`)

Sin permiso: `POST /login`, `/logout` y `/activate`, y `GET /me`.

| Ruta | Permiso | Qué hace |
|---|---|---|
| `GET /employees` | `EMPLOYEE_READ` | Empleados, activos e inactivos |
| `POST /employees` | `EMPLOYEE_WRITE` | Alta, con PIN temporal y fecha de ingreso |
| `POST /employees/{id}/reset-pin` | `PIN_RESET` | PIN temporal nuevo |
| `POST /employees/{id}/deactivate` · `/reactivate` | `EMPLOYEE_WRITE` | Baja y reingreso, con su fecha (`?date=`) |
| `POST /employees/{id}/site` · `/punch-mode` · `/attendance-control` | `EMPLOYEE_WRITE` | Su sede, su forma de marcar y si tiene control de horario |
| `GET /employees/{id}/employment-periods` | `EMPLOYEE_READ` | Historial laboral |
| `PUT /employees/{id}/employment-periods/{periodId}` | `EMPLOYEE_WRITE` | Corregir las fechas de un período |
| `GET /mobile-devices` | `EMPLOYEE_READ` | Celulares registrados |
| `DELETE /mobile-devices/{employeeId}` | `DEVICE_RELEASE` | Liberar un celular |
| `GET /remote-work?employeeId=` | `EMPLOYEE_READ` | Teletrabajo que no ha terminado |
| `POST /remote-work` · `DELETE /remote-work/{periodId}` | `REMOTE_WORK_MANAGE` | Registrar y quitar teletrabajo |
| `GET /leaves?employeeId=` | `EMPLOYEE_READ` | Permisos, también los anulados |
| `POST /leaves` · `/leaves/{id}/cancel` | `LEAVE_MANAGE` | Registrar y anular un permiso |
| `GET /daily-report?date=` | `REPORT_READ` | Marcaciones de un día |
| `GET /lateness?date=` | `REPORT_READ` | Atrasos del día; también quién falta (`missing`), quién tiene permiso (`justified`) y si es feriado |
| `GET /attendance-summary?from=&to=` | `REPORT_READ` | Novedades de nómina (hasta 62 días; por defecto, el mes actual) |
| `GET /punches?from=&to=` | `REPORT_READ` | Marcaciones tal cual (hasta 92 días). Filtros: `employeeId`, `siteId`, `includeAnnulled` |
| `GET /punches/{id}/photo` | `PHOTO_READ` | Foto de una marcación |
| `GET /punch-corrections/day?employeeId=&date=` | `REPORT_READ` | Marcas de una persona en un día, con las anuladas |
| `POST /punch-corrections/manual` · `/annulments` | `PUNCH_CORRECT` | Agregar una marca olvidada y anular una equivocada |
| `GET /sites` | `EMPLOYEE_READ` | Sedes |
| `POST /sites` · `PUT /sites/{id}` · `POST /sites/{id}/deactivate` · `/reactivate` | `COMPANY_SETTINGS` | Administrar las sedes |
| `GET /company/punch-settings` · `PUT` y `DELETE /company/desk-settings` | `COMPANY_SETTINGS` | Forma de marcar por defecto y ubicación de la oficina |
| `GET` y `PUT /company/rules` | `COMPANY_SETTINGS` | Reglas de marcación |
| `GET` y `POST /company/schedule` · `DELETE /company/schedule/{id}` | `COMPANY_SETTINGS` | Horario por versiones |
| `GET /company/holidays?year=` | `REPORT_READ` | Feriados del año |
| `POST /company/holidays` · `PUT` y `DELETE /company/holidays/{id}` · `POST /company/holidays/import?year=` | `COMPANY_SETTINGS` | Administrar los feriados y copiar los nacionales |
| `GET` y `POST /privacy` · `POST /privacy/preview` | `COMPANY_SETTINGS` | Aviso de privacidad: ver, publicar y previsualizar |
| `GET /privacy/employees/{id}` | `EMPLOYEE_READ` | Qué versión aceptó un empleado |
| `GET /audit` | `AUDIT_READ` | Historial de cambios, de a 50. Filtros: `page`, `action`, `employeeId`, `from`, `to` (hasta 3 meses) |
| `GET` y `POST /administrators` · `POST /administrators/{id}/role` · `/deactivate` · `/access-link` · `/employee` | `ADMIN_MANAGE` | Administradoras: rol, baja, enlace de acceso y qué empleado es esa persona |

**`origen` de una marcación:** `TABLET` (la tablet leyó el QR), `DESK` (el celular escaneó la PC), `REMOTE` (desde la app, sin QR) o `MANUAL` (la agregó la ADMIN).

**Cambios con `version`:** las reglas y el aviso de privacidad se guardan con la versión que se leyó. Si otra administradora los cambió antes, responde 409.

### Operador (`/api/operator`)

| Ruta | Qué hace |
|---|---|
| `POST /companies` | Crear una empresa |
| `GET` y `POST /companies/{code}/devices` | Tablets. La llave se muestra una sola vez; sin `siteId` queda en la sede principal |
| `POST /devices/{id}/deactivate` | Desactivar una tablet |
| `POST /companies/{code}/administrators` | Crear una administradora, siempre `ADMIN` |
| `POST /administrators/{id}/access-link` · `/deactivate` | Enlace nuevo y baja |
| `GET`, `PUT` y `DELETE /companies/{code}/desk-settings` | Modo escritorio y ubicación de la oficina |
| `GET` y `PUT /holiday-templates/{year}` | Lista nacional de feriados del año |

Los comandos listos para usar están en [Operación](operacion.md#alta-de-una-empresa).

## Roles del panel

La fuente es `Administrator.Role`.

| Rol | Para quién | Permisos |
|---|---|---|
| `READER` (lectura) | Gerencia, auditoría | `REPORT_READ`, `PHOTO_READ`, `EMPLOYEE_READ`, `AUDIT_READ` |
| `SUPPORT` (soporte) | Equipo de soporte | Los de lectura + `PIN_RESET` y `DEVICE_RELEASE` |
| `ADMIN` (administración) | RR. HH., contabilidad | Todos |

Nadie cambia su propio rol ni se da de baja, y siempre queda al menos una `ADMIN` activa por empresa. Un cambio de rol rige desde la siguiente petición.

## Errores

Todos tienen la misma forma. El `motivo` es estable: el frontend decide por él.

```json
{ "motivo": "TOKEN_YA_USADO", "mensaje": "Este código ya se usó." }
```

Un recurso de otra empresa responde igual que uno inexistente, a propósito.

**Ingreso, sesión y PIN**

| `motivo` | HTTP | Cuándo |
|---|---|---|
| `CREDENCIALES_INVALIDAS` | 401 | Empresa, código o PIN incorrectos, o empleado inactivo (mismo error a propósito) |
| `ACCESO_INVALIDO` | 401 | Panel: correo o contraseña incorrectos, cuenta sin activar o desactivada (mismo error a propósito) |
| `DEMASIADOS_INTENTOS` | 429 | Superó el límite de intentos fallidos de ingreso |
| `SESION_INVALIDA` | 401 | Sin cookie, cookie desconocida o de otro canal (la de la PC no sirve en el celular, ni al revés) |
| `SESION_VENCIDA` | 401 | 15 días sin actividad: hay que ingresar de nuevo |
| `SESION_REEMPLAZADA` | 401 | El empleado ingresó desde otro dispositivo (una sola sesión activa) |
| `SESION_REVOCADA` | 401 | Cerró sesión o la revocó soporte |
| `DISPOSITIVO_NO_REGISTRADO` | 403 | Modo escritorio: el empleado ya tiene otro celular registrado (o este perdió su cookie); soporte lo libera desde el panel |
| `PIN_TEMPORAL` | 403 | Ingresó con un PIN temporal: debe definir el suyo (`POST /api/pin`) antes de pedir un QR |
| `PIN_NO_VALIDO` | 400 | El PIN nuevo no tiene 4 dígitos, es igual al temporal o es obvio (`0000`, `1234`, `4321`…) |
| `PIN_YA_DEFINIDO` | 409 | `POST /api/pin` sin PIN temporal (para cambiarlo, restablecer desde el panel) |
| `ENLACE_NO_VALIDO` | 400 | Enlace de acceso usado, vencido, anulado o desconocido (mismo error a propósito) |
| `CONTRASENA_NO_VALIDA` | 400 | Contraseña de menos de 10 caracteres (o más de 72 bytes, el límite de bcrypt) |
| `SIN_PERMISO` | 403 | Panel: el rol de la sesión no trae el permiso que pide el endpoint |
| `EQUIPO_NO_AUTORIZADO` | 401 | Llave de tablet desconocida o tablet desactivada |
| `OPERADOR_NO_AUTORIZADO` | 401 | Falta la llave del operador, no coincide, o el servidor no tiene huella configurada |

**Marcar**

| `motivo` | HTTP | Cuándo |
|---|---|---|
| `TOKEN_NO_EXISTE` · `TOKEN_VENCIDO` · `TOKEN_YA_USADO` | 422 | El QR no sirve |
| `TOKEN_DE_SESION_CERRADA` | 422 | El QR se pidió con una sesión que ya no está vigente |
| `TOKEN_DE_OTRO_EMPLEADO` | 422 | Modo escritorio: el celular escaneó el QR de la PC de otra persona (el token no se gasta) |
| `SIN_TOKEN` · `FOTO_INVALIDA` | 400 | Falta el token o la foto no es base64 válido |
| `FOTO_MUY_GRANDE` | 413 | La foto supera 200 KB |
| `FUERA_DE_RED` | 403 | El celular y la tablet no están en la misma red |
| `FUERA_DE_ZONA` | 403 | Modo escritorio con `RECHAZAR`: lejos de la oficina o sin ubicación |
| `MARCACION_MUY_SEGUIDA` | 409 | El empleado marcó hace menos del intervalo mínimo de su empresa |
| `EMPLEADO_INACTIVO` | 403 | El empleado fue desactivado: no puede pedir códigos ni marcar, aunque su sesión siga abierta |
| `AVISO_PENDIENTE` | 403 | No aceptó la versión vigente del aviso de privacidad: no puede pedir un QR ni marcar |
| `MARCA_CON_TABLET` | 403 | Ingreso en la PC (con el código y el PIN correctos) de alguien que marca con la tablet |
| `MARCA_DESDE_SU_PC` | 403 | Pedir el QR del celular siendo alguien que marca desde su PC |
| `SIN_TELETRABAJO_HOY` | 403 | Marcar desde la app, sin QR, un día sin teletrabajo |
| `EMPRESA_EN_MODO_TABLET` | 403 | La PC pidió un QR pero la empresa volvió al modo tablet |

**Empleados y administradoras**

| `motivo` | HTTP | Cuándo |
|---|---|---|
| `EMPLEADO_NO_ENCONTRADO` | 404 | Panel: empleado inexistente o de otra empresa (mismo error a propósito) |
| `CODIGO_YA_REGISTRADO` | 409 | Alta de un empleado con un código ya usado en la empresa |
| `FECHA_DE_INGRESO_NO_VALIDA` · `FECHA_DE_BAJA_NO_VALIDA` | 400 | Ingreso de más de 366 días atrás o 60 adelante; baja futura o anterior a su ingreso |
| `EMPLEADO_YA_DE_BAJA` · `EMPLEADO_YA_ACTIVO` | 409 | Dar de baja a quien ya lo está, o reactivar a quien sigue activo |
| `PERIODO_LABORAL_NO_ENCONTRADO` | 404 | Corregir un período de otra empresa o inexistente |
| `PERIODO_LABORAL_SE_CRUZA` · `PERIODO_LABORAL_DEJA_MARCAS` · `PERIODO_LABORAL_DEJA_PERMISOS` | 409 | La corrección se cruza o queda pegada a otro período, o dejaría fuera jornadas o permisos que estaban dentro (si una marca o un permiso están mal, primero se anulan) |
| `ADMINISTRADOR_NO_ENCONTRADO` | 404 | Id de administradora inexistente (o, desde el panel, de otra empresa: mismo error a propósito) |
| `CORREO_YA_REGISTRADO` | 409 | Ya existe una administradora con ese correo (único en todo el sistema) |
| `OPERACION_SOBRE_SI_MISMA` | 409 | Panel: una administradora intentó cambiar su propio rol o darse de baja |
| `ULTIMO_ADMINISTRADOR` | 409 | El cambio dejaría a la empresa sin ninguna `ADMIN` activa |
| `EMPLEADO_YA_VINCULADO` | 409 | Ese empleado ya figura como la misma persona que otra administradora |
| `VINCULO_PROPIO` | 409 | Una administradora intentó quitar o cambiar su propio vínculo con un empleado (solo otra ADMIN puede) |

**Configuración de la empresa**

| `motivo` | HTTP | Cuándo |
|---|---|---|
| `SEDE_NO_ENCONTRADA` · `SEDE_YA_EXISTE` · `SEDE_PRINCIPAL` · `SEDE_CON_EMPLEADOS` · `SEDE_INACTIVA` · `SEDE_PRINCIPAL_SIN_UBICACION` | 404 · 409 | Administración de sedes (ver la API) |
| `SEDE_SIN_UBICACION` | 409 | Poner a marcar desde su PC a alguien cuya sede no tiene ubicación |
| `HORARIO_NO_VALIDO` · `HORARIO_FECHA_PASADA` | 400 | Horario sin días, entrada igual a salida, tolerancia fuera de 0–120, o con fecha anterior a hoy (el pasado no se cambia) |
| `HORARIO_YA_EMPEZO` · `HORARIO_NO_ENCONTRADO` | 409 · 404 | Cancelar un horario que ya rige (se reemplaza con otro desde hoy) o de otra empresa |
| `REGLAS_NO_VALIDAS` | 400 | Reglas incompletas o fuera de rango (intervalo de 10 a 1800 s, jornada de 2 a 24 h) |
| `REGLAS_CAMBIARON` | 409 | Se guardaron las reglas con una `version` vieja: otra administradora las cambió antes |
| `FERIADO_NO_VALIDO` · `FERIADO_YA_EXISTE` · `FERIADO_NO_ENCONTRADO` | 400 · 409 · 404 | Feriado sin fecha o sin nombre; ya hay uno en esa fecha; de otra empresa o inexistente |
| `PLANTILLA_DE_FERIADOS_NO_VALIDA` · `PLANTILLA_DE_FERIADOS_NO_ENCONTRADA` | 400 · 404 | Lista nacional vacía, con fechas de otro año, repetidas o sin nombre; importar un año sin lista |
| `AVISO_NO_VALIDO` | 400 | Aviso sin texto o de más de 8000 caracteres, contacto de más de 200, o días fuera de 30–365 |
| `AVISO_CAMBIO` | 409 | La empresa publicó otra versión del aviso mientras lo leía (empleado) o lo editaba (administradora) |

**Permisos, teletrabajo y correcciones**

| `motivo` | HTTP | Cuándo |
|---|---|---|
| `PERMISO_NO_VALIDO` · `PERMISO_FUERA_DEL_EMPLEO` | 400 | Permiso sin tipo, fechas invertidas o de más de un año, observación larga, o fuera de un mismo período laboral |
| `PERMISO_SE_CRUZA` · `PERMISO_YA_ANULADO` · `PERMISO_NO_ENCONTRADO` | 409 · 409 · 404 | Se cruza con otro permiso aprobado; ya estaba anulado; de otra empresa o inexistente |
| `TELETRABAJO_FECHAS_NO_VALIDAS` · `TELETRABAJO_SE_CRUZA` · `TELETRABAJO_NO_ENCONTRADO` | 400 · 409 · 404 | Períodos de teletrabajo: fechas invertidas, ya terminadas o de más de un año; cruce con otro período; período de otra empresa o inexistente |
| `CORRECCION_NO_VALIDA` · `CORRECCION_FUERA_DEL_MES` · `CORRECCION_FUERA_DEL_EMPLEO` | 400 | Corrección sin tipo, hora o motivo, a futuro o con nota larga; de un día fuera del mes en curso; de un día en que no trabajaba en la empresa |
| `AUTOCORRECCION_NO_PERMITIDA` | 403 | Una ADMIN intentó corregir sus propias marcas habiendo otra ADMIN activa que puede hacerlo |
| `MARCACION_NO_ENCONTRADA` · `MARCACION_YA_ANULADA` | 404 · 409 | Anular una marca de otra empresa o inexistente; o que ya estaba anulada |

**Reportes e historial**

| `motivo` | HTTP | Cuándo |
|---|---|---|
| `PERIODO_NO_VALIDO` | 400 | Novedades de nómina de más de 62 días o con las fechas invertidas |
| `MARCACIONES_RANGO_NO_VALIDO` | 400 | Marcaciones crudas sin fechas, invertidas o de más de 92 días |
| `MES_NO_DISPONIBLE` | 400 | App del empleado: un mes futuro o anterior a los 2 últimos |
| `HISTORIAL_FILTRO_NO_VALIDO` | 400 | Historial con un rango de más de 3 meses o invertido |
| `FOTO_NO_ENCONTRADA` | 404 | Marcación sin foto, inexistente o de otra empresa (mismo error a propósito) |

**Operador**

| `motivo` | HTTP | Cuándo |
|---|---|---|
| `EMPRESA_YA_EXISTE` | 409 | Alta de empresa con un código ya usado |
| `EMPRESA_NO_ENCONTRADA` | 404 | Operador con un código de empresa inexistente |
| `EQUIPO_NO_ENCONTRADO` | 404 | Desactivar una tablet inexistente |
| `DATOS_NO_VALIDOS` | 400 | Código de empresa, nombre o color con formato no válido |

## Probar con curl

Con `quarkus:dev` corriendo. Los 15 segundos de vida del QR son justos para copiar a mano; para probar con calma:

```shell
ASISTENCIA_VIGENCIA_TOKEN=2m ./mvnw quarkus:dev
```

```shell
API=localhost:8080/asistencia/api
LLAVE_TABLET=demo-llave-tablet-cambiar-en-produccion

# 1. Ingresar (guarda la cookie en galleta.txt)
curl -s -c galleta.txt -H 'Content-Type: application/json' \
  -d '{"empresa":"demo","codigo":"0142","pin":"1234"}' $API/login

# 2. Aceptar el aviso de privacidad (solo la primera vez): leer su "version" y enviarla
curl -s -b galleta.txt $API/privacidad
curl -s -b galleta.txt -H 'Content-Type: application/json' \
  -d '{"version":"PEGA-LA-VERSION"}' $API/privacidad/aceptar

# 3. Latido de la tablet: responde 204
curl -i -X POST -H "X-Llave-Equipo: $LLAVE_TABLET" $API/latido

# 4. Pedir un QR
curl -s -b galleta.txt -X POST $API/qr/token

# 5. Validarlo
curl -s -H "X-Llave-Equipo: $LLAVE_TABLET" -H 'Content-Type: application/json' \
  -d '{"token":"PEGA-EL-TOKEN"}' $API/validar
```

El paso 5 responde la marcación:

```json
{"nombre":"María Fernanda López","iniciales":"MF","cargo":"Asistente contable","tipo":"ENTRADA","fechaHora":"2026-12-03T20:21:10.914705Z"}
```

Repetir el mismo token da `TOKEN_YA_USADO`; otro token del mismo empleado antes de 60 s, `MARCACION_MUY_SEGUIDA`.
