# Operación y soporte

Para quien instala, da de alta empresas y atiende problemas. Volver al [README](../README.md).

- [Poner en marcha una empresa](#poner-en-marcha-una-empresa)
- [Alta de una empresa](#alta-de-una-empresa) (operador)
- [Tablets y administradoras](#tablets-y-administradoras) (operador)
- [Llave del operador](#llave-del-operador)
- [Problemas frecuentes](#problemas-frecuentes)
- [Último recurso: SQL](#último-recurso-sql)

## Poner en marcha una empresa

1. **Operador:** crea la empresa y su primera administradora, y le entrega el enlace de activación ([cómo](#alta-de-una-empresa)).
2. **ADMIN, en el panel:**
   - **Configuración → sedes.** La «Oficina principal» ya existe. Cada sede lleva su punto en el mapa y su radio: 100 m o más dentro de edificios, donde el GPS es impreciso. Una sede solo con tablets no necesita ubicación.
   - **Configuración → forma de marcar.** El modo escritorio exige ubicar antes la sede principal.
   - **Configuración → horario, reglas, feriados y aviso de privacidad.** Sin horario no se calculan atrasos. Sin un aviso propio rige la plantilla base.
   - **Empleados.** Cada alta entrega un PIN temporal que se muestra una sola vez.
   - **Administradoras.** El resto del equipo, cada quien con su [rol](api.md#roles-del-panel).
3. **Según el modo:**
   - **Tablet:** el operador registra la tablet y se configura `validador.html` con su llave.
   - **Escritorio:** cada empleado abre `escritorio.html?empresa=CODIGO` en su PC.
4. **Empleados:** abren `?empresa=CODIGO` en el celular, [instalan MarcaQR](app-empleado.md#instalar-en-el-teléfono), ingresan con su PIN temporal, definen el suyo y aceptan el aviso de privacidad.

El modo escritorio y el teletrabajo piden permiso de cámara y de ubicación. Si hay un proxy delante, su cabecera `Permissions-Policy` debe permitir `camera=(self)` y `geolocation=(self)`; si no, el navegador los bloquea **sin preguntar**.

## Alta de una empresa

Desde tu equipo. La llave va en una variable para que no quede en el historial de la terminal.

```bash
read -rs LLAVE_OPERADOR   # pega la llave y Enter (no se muestra)
API=https://<host>/asistencia/api/operator   # en desarrollo: http://localhost:8080/asistencia/api/operator

# 1. Empresa (el código es el ?empresa= del enlace de los empleados)
curl -s -H "X-Operator-Key: $LLAVE_OPERADOR" -H 'Content-Type: application/json' \
  -d '{"code":"mi-empresa","name":"Mi Empresa","primaryColor":"#0043BD"}' "$API/companies"

# 2. Tablet: la respuesta trae su llave UNA sola vez → configúrala en validador.html
curl -s -H "X-Operator-Key: $LLAVE_OPERADOR" -H 'Content-Type: application/json' \
  -d '{"name":"Tablet entrada"}' "$API/companies/mi-empresa/devices"

# 3. Administradora: la respuesta trae su enlace de activación (48 h).
#    Envíaselo por un canal de confianza; ella define su contraseña
curl -s -H "X-Operator-Key: $LLAVE_OPERADOR" -H 'Content-Type: application/json' \
  -d '{"name":"Ana Contadora","email":"ana@ejemplo.com"}' "$API/companies/mi-empresa/administrators"
```

## Tablets y administradoras

```bash
# Olvidó la contraseña o venció el enlace: uno nuevo (anula los anteriores)
curl -s -X POST -H "X-Operator-Key: $LLAVE_OPERADOR" "$API/administrators/5/access-link"
# Desactivar una administradora
curl -s -X POST -H "X-Operator-Key: $LLAVE_OPERADOR" "$API/administrators/5/deactivate"

# Ver las tablets · desactivar una perdida (su llave deja de servir al instante)
curl -s -H "X-Operator-Key: $LLAVE_OPERADOR" "$API/companies/mi-empresa/devices"
curl -s -X POST -H "X-Operator-Key: $LLAVE_OPERADOR" "$API/devices/7/deactivate"

# Modo escritorio. Lo normal es que lo active la ADMIN en el panel; esto es para soporte (DELETE vuelve a tablet)
curl -s -X PUT -H "X-Operator-Key: $LLAVE_OPERADOR" -H 'Content-Type: application/json' \
  -d '{"latitude":-2.170998,"longitude":-79.922359,"radiusM":150}' "$API/companies/mi-empresa/desk-settings"
```

La lista nacional de feriados de cada año también la mantiene el operador: `PUT /api/operator/holiday-templates/{year}`.

## Llave del operador

El servidor guarda solo su huella. Para crearla o rotarla, en el servidor del lab:

```bash
LLAVE=$(openssl rand -hex 32); echo "$LLAVE"          # guárdala en tu gestor y limpia la pantalla
HUELLA=$(printf %s "$LLAVE" | sha256sum | cut -d' ' -f1)   # en macOS: shasum -a 256
sudo k3s kubectl -n asistencia create secret generic asistencia-operador \
  --from-literal=ASISTENCIA_OPERATOR_KEY_HASH="$HUELLA" --dry-run=client -o yaml | sudo k3s kubectl apply -f -
sudo k3s kubectl -n asistencia rollout restart deployment/asistencia-app
```

## Problemas frecuentes

### El empleado olvidó su PIN

Panel → Empleados → **Restablecer PIN**. Genera uno temporal y cierra su sesión del celular.

### El empleado cambió o perdió su celular

En el modo escritorio ve «Este celular no está registrado». Panel → Empleados → **Liberar celular** (rol de soporte o administración). La sesión del celular anterior se cierra al instante y el próximo con el que ingrese queda registrado.

### Un teléfono quedó atascado

No se actualiza o muestra la pantalla en blanco. En ese teléfono: ajustes del sitio → *Borrar datos*, y abrir de nuevo el enlace de la empresa. Solo tendrá que ingresar otra vez. En el modo escritorio, además hay que **liberar su celular**, porque se borra también la cookie que lo registra.

### Tras un despliegue la app sigue en la versión anterior

Es normal por un rato: el pie dice «(se está actualizando)» y se aplica sola en un momento seguro ([cómo](app-empleado.md#actualización)). Si persiste:

1. Mira la consola del service worker: `MarcaQR: no se pudo descargar …` dice qué archivo falla.
2. Comprueba que el proxy no limite los archivos estáticos (el `limit_req` de nginx).

### Muchos teléfonos atascados

Procedimiento correctivo para un service worker defectuoso:

1. Desplegar con `ASISTENCIA_PWA_SERVICE_WORKER=false`.
2. Cada teléfono, al abrir la app, borra la caché de MarcaQR y desinstala el service worker. La sesión se conserva.
3. Corregido el problema, volver a `true`.

La variable está en el `deployment.yaml` con `true` para que el interruptor quede a la vista.

## Último recurso: SQL

Solo si el panel no alcanza. Revocar las sesiones de un empleado:

```sql
UPDATE employee_session SET revoked_at = now(), revoke_reason = 'ADMIN'
WHERE revoked_at IS NULL
  AND employee_id = (SELECT e.id FROM empleado e JOIN company c ON c.id = e.company_id
                     WHERE c.code = 'mi-empresa' AND e.codigo = '0142');
```

En el lab: `sudo k3s kubectl -n asistencia exec -it asistencia-postgres-0 -- psql -U asistencia -d asistencia`.
