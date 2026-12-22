# Estado del trabajo

Actualizado: 22-dic-2026. Resumen para retomar el trabajo desde cero. El detalle está en cada plan.

## Dónde estamos

`main` está en `f7d088d8`, con los PR hasta el #77: ya incluye la mensajería (V26), la moneda por gimnasio (V27) y su corrección (V28). El fork de producción ya está en ese mismo commit; falta confirmar en el log de Render que aplicó hasta la V28.

| Trabajo | Rama | Estado |
|---|---|---|
| B. Suscripciones de los gimnasios, API, con la V29 | `feat/suscripciones-api` (#76) | Listo para mergear, primero. Está en borrador: hay que marcarlo como listo |
| C. Panel de plataforma nuevo y aviso al dueño | `feat/suscripciones-web` (#78), sale de B | Listo para mergear, después de B. También en borrador |
| D. Finanzas | `fix/finanzas` (#79) | Listo para mergear, después de C |
| Entrenamiento del socio | `docs/plan-registro-entrenamiento.md` | En `main` hasta el PR 4 (#70). Falta probarlo en un celular y el PR 6 |

## Ramas en curso

### `feat/suscripciones-api` (B)

Las reglas y el contrato quedan en `docs/plan-suscripciones.md` de esa rama. Los gimnasios que ya existen quedan sin cobro: ninguno puede suspenderse al desplegar.

### `feat/suscripciones-web` (C)

Rehace `/plataforma` con identidad propia (neutro, un acento que no es rojo), lista en tabla, detalle en su propia ruta y aviso al dueño 7 días antes de vencer.

B y C se probaron juntos en local, en navegador, contra la API real y con una base PostgreSQL temporal: alta, precio, pago, anulación, días, margen, suspensión, pago y vuelta. Falta probarlo en un celular.

### `fix/finanzas` (D, desde `main`)

1. `/admin/finanzas` es otra vez su propia pantalla: balance, movimientos y cuentas para transferencias. Membresías > Renovaciones solo renueva y enseña esos pagos.
2. «Balance por categoría» incluye todas las categorías, y su suma siempre es el balance neto.
3. Un pedido de la app entra como ingreso con la fecha en que se paga. Los movimientos viejos no cambian.
4. Los negativos se ven «- US$ 165.00».

**Por decidir:** Finanzas suma solo los movimientos de caja, no los pagos de membresía; Reportes suma los dos, así que sus balances no coinciden. Ya era así antes.

## Orden que hay que respetar

1. Se mergea en este orden: #76, #78 y #79. Antes de sincronizar el fork, confirmar que producción aplicó la V28 y hacer un respaldo en Neon.
2. C se mergea después de B, y llega a producción antes de 30 días desde el primer gimnasio que se registre con B: sin C no hay pantalla para cobrarle ni darle más días, y se suspendería al terminar su prueba.
3. La API tiene que estar en producción antes de repartir la app nueva: el chat y la pantalla «Entrenar» (V25) la necesitan. Confirmar en el log de Render que la V25 ya está.

## Hecho

- #77, correcciones del #75: la V28 devuelve a cada gimnasio su moneda; el chat no se salta mensajes ni los marca leídos sin mostrarlos; solo se asigna a entrenadores; estado de cada pago en Recepción.
- #75: mensajería socio–entrenador (V26), moneda por gimnasio (V27) y pestañas en Membresías y Tienda.
- Web, datos reales (#74): cifras, facturas y administración sin datos fijos; la pantalla de Configuración ya no trae ajustes que nadie usa.
- Entrenamiento, PR 4 (#70): pantalla «Entrenar». El PR trae los pasos para probarla en un celular; no repartirla antes.
- Web, pie de la portada (#73): descripción, secciones, acceso para gimnasios y contacto real.
- Web, legibilidad (#72): diálogo propio, tildes, estados con su color, etiquetas, contraste y borde de los campos. Falta verla en un iPhone real.
- Web, Mi perfil del administrador (#71): muestra solo datos reales.
- Roles, PR 3 y 4 (#68 y #69): el superadmin queda fuera de los gimnasios y tiene su panel en `/plataforma`, con entrada en `/plataforma/acceso`.
- Roles, PR 1 (#64): el administrador edita la marca de su gimnasio; el último administrador activo no se puede quitar.
- Entrenamiento, PR 1 (#62): editar una rutina ya no borra los ejercicios completados.
- Seguridad (#61): la API no arranca sin secretos propios fuera del perfil `local`; cambiar el correo propio pide la contraseña.
- Spring Boot 4.0.11 (#63).

## Pendiente

- Entrenamiento: probar #70 en un celular, y programar el PR 6 `feat/app-record-historial`. El PR 5 (descanso en segundo plano) quedó fuera de alcance.
- Roles: confirmar que se completaron los pasos de la sección 7 de su plan, incluida la variable `PLATAFORMA_ADMIN_EMAIL` en Render.
- El soporte abierto de Spring Boot 4.0.x termina el 31-dic-2026: planear el paso a 4.1.x.

### Detalles menores que quedaron de los PR de la web

- Con un color de gimnasio muy claro, la letra blanca de los botones no se lee. Ya pasaba antes.
- Los diálogos de contraseña de Personal y de Socios, y los de Horario, no usan el control de foco nuevo.
- La API no dice qué campo falló al guardar, así que esos errores salen como mensaje general.
- La API redacta algunos mensajes sin tildes, como «La cuenta del socio esta desactivada». Se corrigen en la API.
- En el inicio de recepción, la columna «Membresía» de los pagos siempre dice «Pago registrado» y «Vencimientos» no pasa de 8: es lo que manda la API.
- Un teléfono real que termine en siete ceros se toma por uno de ejemplo y no se muestra.
- En el inicio del administrador, a 820 px se corta un monto de cuatro cifras en «Ingresos mes».

### Detalles menores que quedaron de finanzas (#79)

- **Hora corrida:** la API manda muchas fechas sin zona y en la hora del servidor (UTC). Lo que pasa desde las 6 de la tarde se ve con la fecha del día siguiente en Renovaciones, facturas, transferencias, asistencias, notificaciones y mensajes, y en los pagos de la app. En Finanzas ya está corregido, y las sumas por mes están bien. Se arregla igual en el resto: mandar un instante con zona.

### Detalles menores que quedaron del chat (#75 y #77)

- Si se abre el primer chat de un socio dos veces a la vez, una de las dos puede dar un error 409; al reintentar funciona.
- Al crear una rutina, un entrenador desactivado que conserva el rol todavía puede quedar asignado.
- En un celular, mirar que la barra de estado y el teclado no tapen el encabezado ni el campo de texto del chat.

### Detalles menores que quedaron del PR 1 de roles

- Un gimnasio sin nombre guardado en su configuración ve el campo vacío, no el nombre con que se registró.
- Dos gimnasios que piden el mismo nombre a la vez: uno se rechaza, pero el mensaje habla del correo.
- Se acepta un nombre hecho solo de espacios duros (U+00A0).
- Con tres cambios de personal casi simultáneos, un gimnasio podría quedarse sin administrador.
- Volver a guardar sin cambiar el nombre no corrige uno desfasado.

### Detalles menores que quedaron del PR 4 de roles

- Con la sesión de plataforma vencida y dos pedidos a la vez, se termina en `/login` y no en `/plataforma/acceso` (`services/api.ts`, rama del 401): el segundo ya no sabe el rol. Se entra escribiendo la dirección.
- Ante un 403, `/plataforma` solo dice que no pudo cargar la lista. Pasa si en otra pestaña se entró con una cuenta de gimnasio.
- El cierre por inactividad es por pestaña, pero cierra la sesión de todas. Ya pasaba antes.
- Si se toca «Actualizar» y enseguida se suspende un gimnasio, una respuesta atrasada podría mostrarlo activo hasta volver a actualizar.
- En el primer cambio de contraseña de la plataforma, el título y los colores son los del último gimnasio.

### Puntos débiles conocidos de la app «Entrenar» (#70)

- La migración de Room 1→2 se probó en la computadora, no actualizando un APK real.
- Con dos sesiones el mismo día, «la vez pasada» puede no ser la primera de ese día: la API la excluye.
- Si las series suben un día después de desmarcar un ejercicio, la API podría volver a marcarlo.
- Con la sesión vencida, «Entrenar sin conexión» muestra las rutinas a quien tenga el celular. Se quita cerrando sesión.
- `assembleDebugAndroidTest` no compila: `AvisosScreenInstrumentedTest.kt:71` usa `BarraNavegacion`, que no existe.

### Avisos para los próximos PR de entrenamiento

**PR 6, `feat/app-record-historial`:** al paginar el historial, pedir desde el día siguiente a la última fecha y descartar repetidas.

**Fallo anterior, sin corregir:** desmarcar un ejercicio que se marcó otro día y ya subió no lo quita, porque la API borra solo el check de esa fecha.

## Siguiente paso

1. Mergear A y sincronizar producción.
2. Terminar B, después C, y mergearlos en ese orden. Después, `fix/finanzas`.
3. Probar en un celular la app: «Entrenar» (#70) y el chat.
4. Entrenamiento, PR 6.

## Cómo se trabaja

- Una rama y un PR por bloque, con pruebas escritas antes que el código y una revisión independiente antes de abrir el PR.
- Nadie hace push a `main`; los PR los revisa y mergea Gabo.
- Ninguna clave, correo personal ni contraseña en el repositorio: es público.
- Cómo compilar y probar: `docs/DEVELOPMENT.md`. Migraciones: `docs/MIGRACIONES.md`.
