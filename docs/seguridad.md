# Seguridad y privacidad

Qué protege el sistema hoy y qué falta. Volver al [README](../README.md).

## Pendiente antes de producción

- [ ] **Proxies de confianza:** configurar `quarkus.http.proxy.trusted-proxies` y comprobar que nadie pueda falsificar `X-Forwarded-For` desde afuera. De la IP dependen la validación de red y el límite de intentos.
- [ ] **Tablets reales** registradas con el operador.
- [ ] **Revisión legal** de la plantilla del aviso de privacidad y contrato de encargo del tratamiento con cada cliente.

## El QR y la marcación

- **De un solo uso y vence a los 15 s:** una captura vieja no sirve. El bloqueo de su fila impide usarlo dos veces en paralelo.
- **Atado a la sesión que lo pidió:** si la sesión se cierra, el QR deja de servir.
- **En orden por empleado,** con un intervalo mínimo: evita dos ENTRADA seguidas y salidas accidentales.
- **Un rechazo deshace todo:** el QR queda sin gastar.
- **Foto de respaldo:** disuade y sirve de evidencia. Sin reconocimiento facial ni plantilla biométrica.

**Modo tablet.** El celular al pedir el QR y la tablet al validar deben tener la misma IP. Se lee de la conexión, nunca del cuerpo de la petición.

**Modo escritorio.** Solo sirve el QR de la PC **del mismo empleado**, escaneado con **su celular registrado**:

- El primer ingreso registra el celular con un secreto en la cookie `dispositivo` (400 días). Otro celular no entra aunque tenga el código y el PIN, hasta que soporte libere el anterior.
- La ubicación se compara con las sedes; la precisión del GPS solo se guarda como dato.
- **Limitación conocida:** un GPS falso no se detecta. Quedan como respaldo la foto y la marca «fuera de zona».

## Ingreso y sesiones

| Quién | Cómo se identifica | Cómo se guarda | Vence |
|---|---|---|---|
| Empleado, celular | Código + PIN | PIN con bcrypt | 15 días sin uso |
| Empleado, PC | Código + PIN | PIN con bcrypt | 8 h sin uso |
| Administradora | Correo + contraseña (10 caracteres o más) | bcrypt | 8 h sin uso |
| Tablet | Llave aleatoria | Huella SHA-256 | Al desactivarla |
| Operador | Llave aleatoria | Huella SHA-256, fuera de la base | Al rotarla |

- **La sesión vive en el servidor:** la cookie lleva un valor aleatorio de 256 bits y la base, solo su huella. Es `HttpOnly`, `SameSite=Strict` y `Secure`. Revocarla es inmediato.
- **Una sesión activa por empleado y canal** (celular y PC).
- **PIN temporal:** el panel lo genera al azar y el servidor no entrega QR hasta que el empleado define el suyo. Nadie más conoce el definitivo.
- **Enlaces de acceso:** de un solo uso, 48 h. El token va tras `#`, así no viaja al servidor al abrir la página. Uno nuevo anula los anteriores, y definir la contraseña cierra las sesiones abiertas.
- **Límite de intentos** por cuenta y por IP. Usar un enlace de acceso borra los fallos de la cuenta, no los de la IP.
- **Mismo error** para código inexistente, PIN errado o empleado inactivo: no se revela cuál fue.
- **El operador no ve empleados ni marcaciones.** Sin huella configurada, su API rechaza todo.

## Aislamiento entre empresas

La empresa sale siempre de la sesión o de la llave, nunca de un dato que mande el cliente. Como último candado, la base impide relacionar filas de dos empresas con llaves foráneas compuestas. El empleado ve solo lo suyo: su asistencia no lleva un id en la URL que se pueda cambiar.

## Nada se borra ni se edita a escondidas

- **Correcciones:** una marca equivocada se **anula** (queda tachada, con motivo) y una olvidada se agrega como **manual**. Solo la ADMIN, solo en el mes en curso, y nadie corrige las suyas si hay otra ADMIN activa. Si es la única, queda como «Autocorrección».
- **Bitácora de solo agregar:** cada escritura del panel y del operador guarda quién, cuándo y qué cambió. La base rechaza `UPDATE`, `DELETE` y `TRUNCATE`. Nunca guarda PIN, llaves, enlaces ni notas.

## Privacidad (LOPDP)

- **Aviso antes de marcar:** sin el «Entendido» de la versión vigente no hay QR ni marca. Cada versión publicada se conserva tal cual y cada «Entendido» queda con su fecha: la empresa puede mostrar qué texto leyó cada persona.
- **Las fotos y la ubicación vencen:** cada madrugada se borran la foto, las coordenadas, la precisión y la distancia de las marcas que cumplieron el plazo de su empresa (30 a 365 días). La marca se queda, incluida la IP.
  - El sello `datos_borrados_en` evita leer una marca borrada como «sin ubicación».
  - Repetir la tarea o correrla en dos réplicas no hace daño; si el servidor estaba apagado, la siguiente pasada borra lo atrasado.
  - Queda en el log, no en la bitácora: no lo hace una persona.
  - Bajar los días borra lo más antiguo esa madrugada; subirlos no recupera nada.
- **Lo que se exporta no lleva coordenadas ni notas:** solo la sede y si fue fuera de zona. La foto se pide aparte, exige permiso y nunca queda en la caché del navegador.
- **El motivo del teletrabajo no se guarda:** podría ser un dato de salud.
