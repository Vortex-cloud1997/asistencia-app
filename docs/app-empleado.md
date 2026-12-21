# App del empleado (MarcaQR)

La PWA que usa el empleado en su celular. Volver al [README](../README.md).

## Instalar en el teléfono

| Teléfono | Cómo |
|---|---|
| Android con Google (Chrome) | Abrir el enlace de la empresa → **Instalar MarcaQR** (o menú ⋮ → *Instalar aplicación*) |
| Android sin servicios de Google (Huawei, LeaOS…) | Menú del navegador → *Añadir a pantalla de inicio*. Es un acceso directo: abre en el navegador |
| iPhone | Solo desde **Safari**: *Compartir* → *Agregar a inicio*. La app muestra esta ayuda una vez |

Es opcional: en el navegador funciona igual.

## Qué ve el empleado

1. **Primer ingreso:** entra con su PIN temporal y define uno propio. Lo mismo tras un restablecimiento.
2. **Aviso de privacidad:** lo lee y toca «Entendido» antes de poder marcar. Si la empresa publica otra versión, vuelve a aparecer. El enlace «Privacidad» del pie permite releerlo.
3. **Marcar,** según su forma:
   - **Tablet:** muestra su QR, que se renueva solo.
   - **Escritorio:** toca «Marcar», escanea el QR de **su** PC y se toma una foto.
   - **Teletrabajo** (quien marca con tablet): marca desde la app, con foto y ubicación.
4. **Su asistencia:** la línea de hoy, los avisos (falta la entrada, falta la salida, ayer quedó sin salida) y «Ver mis marcaciones», con el mes en curso y los 2 anteriores. Ve **lo mismo que RR. HH.** ([por qué](../ARQUITECTURA.md#11-un-solo-cálculo-de-asistencia)).

**Ubicación.** Se escucha desde que toca «Marcar» y se usa la lectura **más precisa** que llegue: deja de escuchar con ±30 m o mejor, y si no llega, espera hasta 3 s más. Dentro de un edificio la primera lectura suele errar por decenas de metros; por eso conviene un radio de 100 m o más.

## Cómo se comporta

- **Empresa:** sale del enlace (`?empresa=…`) o de la última usada; nunca se elige otra. Con una sesión abierta, el enlace de otra empresa no la cambia: solo avisa.
- **Sin datos personales en el teléfono:** el perfil se pide al servidor en cada apertura.
- **Al abrir o volver a la app:** muestra «Actualizando tu credencial…» hasta validar con el servidor.
- **Sin conexión:** ni QR ni datos personales; reintenta a los 5, 10, 20 y 30 s.
- **En segundo plano:** no pide QR ni deja uno en pantalla.
- **Salir sin conexión:** borra lo local de inmediato y cierra la sesión en el servidor al volver la red.
- **Celular y PC tienen sesiones separadas** (cookies `sesion` y `sesion_pc`): entrar en una no cierra la otra.

## Actualización

La versión nueva se descarga en segundo plano y se aplica sola en un momento seguro: al abrir o volver a la app, en el ingreso o al pasar a segundo plano. **Nunca** con el QR en pantalla ni con un PIN a medio escribir.

- **Pie de la app:** `v·3e43170 · app ac16e2` es la versión del servidor y la del código del teléfono. Si el teléfono va atrasado, agrega «(se está actualizando)».
- **La descarga** va de a 4 archivos y reintenta los `429`, `5xx` y cortes de red.
- **Despliegues:** durante un rato conviven teléfonos con la versión nueva y la anterior, así que la API debe servir a las dos. Romperla exige dos despliegues.

## Por dentro

- **Service worker (`sw.js`):** guarda solo la interfaz del empleado, según la lista fija de `ServiceWorkerResource`. La API, el validador y el panel siempre van a la red. Su `VERSION` es la huella de esos archivos: cada cambio llega solo.
- **Manifiesto por empresa:** la página elige `app.webmanifest?empresa=…` antes de arrancar, y el servidor genera un `start_url` con el código de la empresa. Así no depende de que el iPhone herede el almacenamiento de Safari. Va siempre a la red (`no-store`); el `id` y el `scope` no cambian nunca.
- **Instalaciones antiguas sin empresa:** la pantalla permite pegar el enlace recibido (solo del mismo origen y ruta). No hace falta reinstalar.
- **Caché HTTP:** API `no-store`; páginas, JS, CSS, imágenes y manifiesto `no-cache` (se revalidan).
