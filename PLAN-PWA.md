# MarcaQR — Requerimientos y plan de implementación

Estado: decisiones funcionales acordadas; implementación pendiente salvo los PNG preparados.

Este documento define la primera iteración de MarcaQR, la PWA del empleado. El trabajo puede avanzar en el laboratorio sin esperar el contrato ni las reglas de horarios, nómina y horas extras del cliente.

## 1. Decisiones acordadas

| Tema | Decisión |
|---|---|
| Nombre de la app del empleado | MarcaQR |
| Identidad instalada | Nombre e icono de MarcaQR para todas las empresas |
| Icono elegido | Opción C: fondo azul, símbolo blanco de reloj/confirmación y marco de escaneo |
| Identidad dentro de la app | Nombre, logo y colores de la empresa |
| Nombres actuales | Conservar nombres técnicos, repositorios, validador y administración; sin renombrado general |
| Ruta pública | Mantener `/asistencia/` |
| Dominio definitivo | Pendiente de confirmación de la empresa; `marcaqr.com` es ilustrativo, no un dominio contratado |
| Empresas | Una misma aplicación para todas |
| Datos | Una base y un esquema compartidos, con pertenencia a empresa mediante `company_id` |
| Aislamiento | Obligatorio y comprobado con pruebas automatizadas antes de habilitar varias empresas |
| Teléfonos | Android y iPhone; ambos disponibles para pruebas reales |
| Instalación | Opcional; uso completo desde navegador o PWA |
| Autenticación inicial | Código de empleado y PIN |
| Duración de sesión | Vencimiento tras 15 días de inactividad válida, controlado por el servidor |
| Uso frecuente | Renueva el plazo; sin límite absoluto acordado que obligue a ingresar periódicamente |
| Sesiones simultáneas | Una sola sesión activa por empleado; un nuevo login válido revoca la anterior |
| Cambio de teléfono o navegador | Permitido con código y PIN, sin autorización previa del administrador |
| Pérdida o robo | El administrador de la empresa puede revocar el acceso del empleado |
| Identificación física | Fuera de esta iteración; no se promete identificar un teléfono físico |
| Sin conexión al servidor | Solo interfaz genérica y aviso; sin QR ni datos personales |
| Actualizaciones | Aviso y botón «Actualizar»; sin recarga automática que interrumpa una marcación |
| HTTPS de laboratorio | Disponible según lo informado: celular como proxy con Tailscale y certificados |
| Biometría y passkeys | Iteración posterior |

**La regla final es una sesión activa, no una instalación o un teléfono autorizado.** Queda descartado exigir intervención del administrador para cada cambio de instalación.

## 2. Experiencia del empleado

1. Recibe el enlace de su empresa dentro de nuestro dominio.
2. Abre MarcaQR con el nombre, logo y colores correspondientes.
3. Ingresa con su código y PIN.
4. Usa el navegador o instala opcionalmente MarcaQR.
5. Abre su credencial sin volver a ingresar mientras la sesión siga activa.
6. Obtiene QR nuevos del servidor cuando se cumplen las reglas de acceso y red.
7. Si entra desde otro contexto con código y PIN, la sesión anterior queda revocada.
8. Si no hay comunicación con el servidor, ve únicamente la interfaz genérica y un aviso.
9. Decide cuándo aplicar una actualización disponible.

Ejemplos de enlaces, sujetos al dominio definitivo:

```text
https://dominio/asistencia/?empresa=vm
https://dominio/asistencia/?empresa=abc
```

El código público identifica a la empresa para presentar el ingreso. No concede acceso ni sustituye la autorización. Tras autenticar, la empresa de las operaciones debe proceder de la sesión validada por el servidor.

La app debe recordar la selección para futuras aperturas desde el icono. Si no hay sesión ni selección válida, debe solicitar el enlace de la empresa, sin elegir otra silenciosamente. Una selección guardada no autoriza acceso. Un enlace de otra empresa no debe mezclar su identidad con los datos de una sesión existente.

## 3. Alcance y exclusiones

### Incluido

- PWA instalable del empleado para Android y iPhone.
- Manifest, iconos, ayuda de instalación y accesibilidad.
- Caché limitada a la interfaz genérica.
- Estados de conexión, sesión y QR; recuperación al volver de segundo plano.
- Actualización voluntaria sin reinstalación habitual.
- Identificación y personalización de empresa.
- Backend multiempresa con aislamiento de datos.
- Sesión única, vencimiento por inactividad y revocación administrativa.
- Pruebas de aceptación, documentación y piloto.

### Fuera de esta iteración

- Huella, Face ID, WebAuthn y passkeys.
- Identificación del teléfono físico y bloqueo permanente por instalación.
- Nombre e icono instalados personalizados por empresa: requerimiento separado.
- Notificaciones, publicación en tiendas y cambio de framework.
- Marcaciones sin conexión y PWA del validador.
- Horarios, nómina, horas extras y reglas pendientes del cliente.
- Compra del dominio y migración definitiva a un VPS.

El validador y la administración conservan sus nombres y funciones. Sí necesitan los ajustes de autorización y pertenencia a empresa que exige el aislamiento.

## 4. Estado de partida y recursos gráficos

Base actual: Quarkus, PostgreSQL, páginas estáticas y cookie de sesión. El plan requiere cambios de backend y migraciones; ya no es solamente una mejora del frontend.

En `src/main/resources/META-INF/resources/`:

| Recurso | Trabajo |
|---|---|
| `index.html` | Identidad, instalación y estados |
| `manifest.webmanifest` | Nombre MarcaQR, identidad estable e iconos |
| `js/empleado.js` | Sesión, empresa, conexión y ciclo de vida del QR |
| `js/api.js` | Manejo de errores y peticiones sensibles sin caché |
| `css/estilos.css` | Estilos de la app y personalización sin afectar otras pantallas |
| `js/pwa.js` | Crear: instalación y coordinación de actualización |
| `sw.js` | Crear: paquete estático y actualización |
| `validador.html`, `hoy.html` | Verificar regresiones y aislamiento |

PNG preparados en `img/pwa/`:

| Archivo | Tamaño |
|---|---:|
| `marcaqr-master.png` | 1024 × 1024 |
| `icon-192.png` | 192 × 192 |
| `icon-512.png` | 512 × 512 |
| `icon-maskable-192.png` | 192 × 192 |
| `icon-maskable-512.png` | 512 × 512 |
| `apple-touch-icon.png` | 180 × 180 |

Los tamaños están verificados. Falta validar recortes, contraste y legibilidad en teléfonos y conectarlos al manifest y HTML. Las variantes maskable actuales proceden del mismo diseño: comprobar que lo esencial cabe en el círculo central de seguridad de diámetro 80 % del lado. No hay un maestro SVG definitivo preparado.

Mantener el favicon compartido actual hasta definir uno específico para el empleado. Precisar los colores hexadecimales al integrar los recursos, sin cambiar la identidad del resto del sistema.

## 5. Backend: empresas y aislamiento

### Modelo y autorización

- Crear el registro de empresas con código público único, nombre, logo, colores y estado.
- Vincular empleados, equipos, tokens, marcaciones y sesiones a su empresa, directamente o mediante relaciones que garanticen pertenencia inequívoca.
- Permitir el mismo código de empleado en empresas distintas: unicidad de empresa + código.
- Evitar relaciones cruzadas mediante restricciones de base de datos, además de las comprobaciones del backend.
- Autenticar al empleado dentro de la empresa del enlace y vincular la sesión a esa empresa.
- Resolver la empresa del validador desde su credencial autenticada; no confiar en un identificador libre enviado en el cuerpo.
- Restringir consultas, reportes y acciones administrativas a la empresa del actor autenticado.
- Acotar la referencia de red y el latido a la empresa correspondiente.
- Rechazar cruces de empresa en la generación y validación del QR, aunque los identificadores existan.
- Centralizar el contexto de empresa por petición; nunca usar una variable mutable global compartida.
- Rechazar operaciones si falta el contexto de empresa, sin recurrir a una empresa por defecto.
- Definir autorización administrativa antes de exponer la revocación de sesiones.

Los nombres nuevos de clases y variables serán claros y en inglés. Conservar las clases existentes salvo refactorización necesaria. Ejemplos orientativos: `Company`, `CompanyContext` y `EmployeeSession`; el diseño concreto se resolverá al implementar.

### Migración

- Incorporar empresa y restricciones mediante Flyway.
- Asignar los datos existentes a una empresa explícita antes de exigir la pertenencia.
- Mantener los datos demo separados de los de clientes.
- Probar la migración y preparar recuperación antes de aplicarla a datos reales.

### Criterio obligatorio de aceptación

> Ninguna empresa puede consultar, crear, modificar ni eliminar datos de otra. El aislamiento debe diseñarse y comprobarse con pruebas automatizadas. No se considera terminado el soporte multiempresa hasta demostrarlo.

Probar con al menos dos empresas, incluyendo códigos de empleado repetidos, identificadores manipulados, credenciales de tablets cruzadas, tokens ajenos, reportes y revocación administrativa. Considerar políticas de PostgreSQL como protección adicional al diseñar; no sustituir con ellas la autorización de aplicación.

## 6. Backend: sesiones

### Política funcional

- Inicio de sesión con empresa, código y PIN válidos.
- Una sesión activa por empleado dentro de su empresa.
- Un login válido reemplaza la sesión anterior de forma atómica, incluso ante ingresos concurrentes.
- Un intento de login fallido no revoca la sesión vigente.
- Vencimiento al alcanzar 15 días desde la última actividad válida.
- Si el plazo ya venció, una petición no puede renovarlo: debe pedir autenticación.
- Sin vencimiento absoluto adicional mientras haya actividad válida frecuente, por decisión de producto.
- Abrir sin conexión no cuenta como actividad.
- Solo la actividad autenticada del empleado con la app visible renueva el plazo; no los recursos estáticos, latidos de tablets ni peticiones anónimas. Pausar renovaciones en segundo plano.
- Salir, revocar acceso o desactivar al empleado impide seguir usando la sesión.
- Invalidar el acceso anterior al cambiar el PIN.

Ejemplo: el empleado usa MarcaQR diariamente y permanece conectado. Si pasan 16 días sin actividad, vuelve a ingresar con código y PIN. Si entra desde otro teléfono, el primero pierde acceso.

### Implementación y consistencia

Diseñar estado de sesión revocable del lado del servidor, identificador impredecible, última actividad y vínculo con empleado y empresa. No basta ampliar la caducidad de la cookie firmada actual. Alinear la duración de la cookie con la renovación del servidor para que no cierre antes una sesión activa.

Conservar `HttpOnly`, `Secure` y `SameSite` adecuados. No guardar credenciales de sesión en `localStorage` ni en caché del worker. Proteger el login frente a intentos automatizados.

La revocación debe comprobarse en las siguientes solicitudes, aunque la cookie siga existiendo. Los QR emitidos por una sesión anterior también deben rechazarse tras revocarla: vincularlos a la sesión o a una versión de autorización y verificarla al marcar.

La sesión de acceso y el token QR son distintos: la primera vence por inactividad; el segundo mantiene su vigencia corta actual de 15 segundos y uso único.

App y navegador pueden compartir o separar almacenamiento según el entorno. Si comparten una sesión válida, abrir otra ventana no es un nuevo login. Si requieren ingresar nuevamente, ese login revoca la sesión anterior. No prometer traslado automático de cookies entre ambos.

## 7. PWA: identidad e instalación

### Manifest y página

- Usar `name` y `short_name`: `MarcaQR`.
- Definir descripción breve, `lang: es` y `display: standalone`.
- Mantener identidad estable común, con rutas relativas compatibles con `/asistencia/`.
- Usar inicialmente `id`, `start_url` y `scope` relativos a la raíz de la app; recuperar la empresa desde sesión o selección guardada al abrir.
- No incluir secretos, empleados ni sesiones en URLs o identidad del manifest.
- Registrar iconos generales y maskable con tamaños y propósitos correctos.
- Añadir `apple-touch-icon` y metadatos coherentes en la página del empleado.
- Mantener MarcaQR como identidad instalada; aplicar la marca empresarial dentro de la interfaz.

El alcance del manifest no autoriza acceso. El worker bajo `/asistencia/` también puede controlar solicitudes del validador y supervisor: excluirlas explícitamente de su caché.

### Instalación opcional

- Android: ofrecer instalación cuando el navegador proporcione `beforeinstallprompt`, tras interacción del usuario.
- No depender de que ese evento aparezca siempre.
- iPhone: ayuda de instalación desde Safari, comprobada en el dispositivo de pruebas.
- Permitir descartar el aviso y seguir usando la web.
- Ocultar sugerencias de instalación en modo instalado.
- Orientar a abrir en el navegador del teléfono si el enlace viene de mensajería.
- Probar acceso desde icono tras instalar, admitiendo que requiera un login nuevo.

## 8. PWA: conexión, datos y QR

| Estado | Comportamiento |
|---|---|
| Inicio o regreso a primer plano | Interfaz genérica y «Actualizando tu credencial…» hasta validar con servidor |
| Sin conexión o servidor inaccesible | Sin QR ni nombre, cargo o código; aviso y «Reintentar» |
| Sesión vencida | Sin credencial; solicitar código y PIN cuando haya comunicación |
| Sesión reemplazada o revocada | Ocultar credencial y solicitar un nuevo ingreso con mensaje claro |
| Fuera de red permitida | No mostrar QR y explicar el requisito de red |
| Conexión recuperada | Validar sesión y empresa; mostrar únicamente un QR nuevo vigente |

Mensaje base: «No pudimos conectar con el servidor. Revisa tu conexión e intenta nuevamente.» Distinguir la falta de conexión del rechazo de autenticación cuando se disponga de una respuesta real.

- Usar `expiraEn` del servidor para controlar el QR; el servidor es la autoridad final.
- Ocultarlo al vencer, detectar pérdida de conexión o pasar a segundo plano.
- Pausar solicitudes al ocultar la app y pedir un token nuevo al regresar.
- Impedir que respuestas antiguas sobrescriban un estado reciente, un logout o un cambio de empresa.
- Evitar temporizadores duplicados y reintentos continuos sin control.
- Usar `navigator.onLine` solo como indicio; no demuestra acceso al servidor.
- No persistir el perfil personal para mostrarlo sin conexión; retirar ese uso del `localStorage` actual.
- No presentar el último QR guardado como alternativa sin red.

### Cierre de sesión sin conexión

1. Ocultar credencial y borrar datos personales locales inmediatamente.
2. Registrar cierre pendiente si el servidor no lo confirmó.
3. Completar el cierre al recuperar conexión antes de restaurar acceso o generar QR.
4. No anunciar cierre confirmado en servidor mientras siga pendiente.

La petición pendiente debe afectar a la sesión que se quiso cerrar, sin revocar accidentalmente una sesión nueva abierta en otro contexto.

## 9. PWA: caché y actualizaciones

### Caché limitada

- Lista explícita de HTML genérico, CSS, módulos JS, biblioteca QR e iconos necesarios.
- Guardar `api.js` significa guardar el código, nunca las respuestas de la API.
- No almacenar tokens QR, perfil, sesiones ni respuestas sensibles en Cache Storage.
- API solo red y `Cache-Control: no-store`; no responder desde caché ni poner marcaciones en cola.
- No cachear `validador.html` ni `hoy.html` como parte de la PWA del empleado.
- No añadir automáticamente recursos externos o cualquier recurso visitado.
- Aplicar la interfaz guardada solo a la entrada del empleado, también con el parámetro de empresa; no devolverla para cualquier ruta.
- No guardar HTML personalizado por empresa en un paquete genérico compartido.
- Paquete completo por versión: si falla un recurso obligatorio, mantener la versión anterior.
- Eliminar solo cachés antiguas propias al activar; mantener las ajenas.
- Mantener una URL estable de `sw.js` y evitar mezclas de HTML y JS incompatibles.

### Actualización voluntaria

1. Descargar y preparar la nueva versión completa.
2. Mostrar «Hay una nueva versión disponible» y el botón «Actualizar».
3. Dejar continuar al empleado hasta que decida actualizar.
4. Al aceptar, ocultar QR y detener solicitudes.
5. Activar la versión nueva y recargar una sola vez.
6. Validar sesión y obtener QR nuevo.

No activar `skipWaiting()` indiscriminadamente ni forzar recargas durante una marcación. Coordinar pestañas y ventanas para que una actualización aceptada en una no interrumpa un QR activo en otra; posponer la activación si hace falta. Mantener compatibilidad temporal de API.

| Recurso | Política prevista |
|---|---|
| `sw.js` | Revalidación (`no-cache`); registro con `updateViaCache: none` si corresponde |
| Manifest y recursos sin huella | Revalidación HTTP |
| Recursos con huella, si se incorporan | Caché larga e `immutable` |
| API sensible | `no-store` |

## 10. Entorno de pruebas y despliegue

El usuario dispone de Android, iPhone y acceso HTTPS mediante celular proxy con Tailscale. Es un entorno informado, pendiente de verificación técnica durante la implementación.

Comprobar:

- Certificado confiable en ambos teléfonos y rutas correctas, incluida la barra final.
- Tipos de contenido de manifest y worker, iconos y ausencia de recursos HTTP mezclados.
- Cookies y política efectiva de caché en Quarkus y proxy.
- IP del empleado y tablet correctamente interpretadas; cabeceras reenviadas aceptadas solo desde proxies confiables.
- Misma red, datos móviles, tablet apagada y cambio de red con app abierta.
- Referencia de red aislada por empresa.

El HTTPS de laboratorio permite avanzar. Antes de distribuir a clientes, definir dominio estable; no prometer migrar automáticamente instalaciones, cookies o almacenamiento al cambiar de origen.

Mantener el flujo de PR, imagen, actualización de `asistencia-k8s` y Argo CD. Validar el workflow vigente antes de desplegar. Este documento no autoriza un despliegue por sí solo.

## 11. Orden de implementación

1. Registrar el comportamiento actual y preparar rama de trabajo según convenciones del repositorio.
2. Diseñar y migrar empresas, relaciones y autorización; probar aislamiento con dos empresas.
3. Implementar sesión única, inactividad y revocación, incluida la invalidación de QR anteriores.
4. Integrar selección de empresa e identidad dentro de la app.
5. Validar los iconos preparados y completar manifest y metadatos.
6. Implementar estados, ciclo de vida del QR y cierre pendiente.
7. Añadir ayuda de instalación, worker y caché limitada.
8. Incorporar actualización voluntaria y coordinación entre ventanas.
9. Ejecutar pruebas automatizadas y pruebas reales Android/iPhone por HTTPS.
10. Documentar uso, soporte y recuperación; desplegar piloto cuando corresponda.

Se pueden preparar recursos gráficos e interfaz antes del backend, pero no habilitar varias empresas sin completar y probar su aislamiento.

## 12. Pruebas de aceptación

Registrar dispositivo, sistema, navegador y versiones; resultado y evidencia.

| Área | Casos obligatorios |
|---|---|
| Empresas | Enlace correcto, empresa desconocida/inactiva, apertura desde icono y cambio de enlace sin mezcla de identidad |
| Aislamiento | Dos empresas, códigos repetidos, IDs manipulados, tokens/tablets cruzados, reportes y revocación ajenos rechazados |
| Migraciones | Datos actuales asignados a empresa explícita y restricciones consistentes |
| Sesión única | Segundo login invalida el primero; login fallido no lo invalida; ingresos concurrentes dejan una sola sesión |
| Inactividad | Uso válido antes de 15 días renueva; al alcanzar el plazo pide login; offline y segundo plano no renuevan |
| Revocación | Logout, administrador, cambio de PIN y desactivación impiden acceso y uso de QR previos |
| Instalación | Android e iPhone, icono/nombre correctos, cancelación y uso web sin instalar |
| App/navegador | Transición con sesión compartida o login nuevo, y mensaje claro en el acceso revocado |
| Sin conexión | Tras carga previa abre interfaz genérica sin QR ni datos personales; primera visita offline sin promesa de disponibilidad |
| QR | Vencido/usado rechazado, ocultamiento al perder conexión o bloquear y token nuevo al volver |
| Cierre pendiente | No restaura acceso antes de completar cierre; no afecta a una sesión nueva ajena al cierre |
| Caché | Sin API ni datos personales; validador y supervisor excluidos; sin mezcla empresarial |
| Actualización | A → B voluntaria, fallo de descarga conserva A, varias ventanas sin interrupción de QR ni bucles |
| Accesibilidad | Texto ampliado, foco visible, áreas seguras, VoiceOver/TalkBack y estados sin depender solo del color |
| Regresiones | Marcación, foto, red, concurrencia, intervalo mínimo y pantallas existentes |

Automatizar especialmente aislamiento, sesión única, límites de inactividad, revocación, carreras entre login/renovación/logout, exclusiones de caché y ciclo de vida del QR. Usar reloj controlado para probar los 15 días sin esperar tiempo real.

Ejecutar las comprobaciones adecuadas, incluido `./mvnw verify`, y registrar qué pruebas se ejecutaron: `skipITs=true` en el POM actual no garantiza ejecución de integración.

## 13. Documentación, pendientes y definición de terminado

Actualizar README con instalación Android/iPhone, acceso web, enlace empresarial, sesión única, vencimiento por inactividad, pérdida de teléfono, funcionamiento offline, actualización y soporte. Mostrar versión discreta para diagnóstico.

Probar recuperación de un worker defectuoso y de clientes con caché anterior. Volver a una imagen anterior no garantiza que los teléfonos abandonen su caché inmediatamente. Mantener un procedimiento correctivo en la misma URL del worker; limpiar datos será último recurso.

Pendientes concretos, sin reabrir decisiones acordadas:

- Dominio definitivo y preparación de producción cuando se confirme el cliente.
- Modelos y versiones reales de Android/iPhone para la matriz de pruebas.
- Colores exactos, descripción de manifest y validación visual de los PNG.
- Diseño técnico de persistencia de sesiones, contexto de empresa y autorización administrativa.
- Reglas empresariales de horarios/nómina fuera de este plan.

**Terminado:** MarcaQR funciona instalada y en navegador en Android/iPhone; respeta empresa y sesión única; renueva el acceso solo por actividad válida y vence tras 15 días de inactividad; permite revocación; no muestra QR ni datos personales sin servidor; actualiza a elección del empleado; conserva las funciones existentes y demuestra el aislamiento multiempresa mediante pruebas automatizadas.
