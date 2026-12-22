# Estado del trabajo

Actualizado: 22-dic-2026. Resumen para retomar el trabajo desde cero. El detalle está en cada plan.

## Dónde estamos

`main` está en `95c5df78`, con los PR hasta el #79: suscripciones de los gimnasios (V29), panel de plataforma y Finanzas. Falta confirmar en el log de Render que producción aplicó hasta la V29.

Todo lo que sigue está listo para mergear, **en este orden**. Cada rama ya trae la anterior, así que no hay choques. Las ocho juntas se probaron en local: API, web y recorrido en navegador.

| Orden | PR | Rama | Qué trae |
|---|---|---|---|
| 1 | el de esta rama | `fix/finanzas-membresias` | Finanzas suma los pagos de membresía; fechas con la hora del gimnasio |
| 2 | #80 | `feat/portada-saasgym` | Portada de SaasGym, pie y legales; la de cada gimnasio pasa a `/g/:slug` |
| 3 | #85 | `feat/pagina-gimnasio` | Página pública de cada gimnasio |
| 4 | #81 | `feat/diseno-acceso` | Diseño de inicio de sesión, registro y contraseña |
| 5 | #83 | `feat/diseno-admin` | Diseño de las pantallas del administrador |
| 6 | #84 | `feat/estados-pantalla` | Estados de carga, vacío y error |
| 7 | #82 | `feat/menu-admin` | Menú de diez opciones, con «Finanzas y reportes» |
| Aparte | #86 | `feat/datos-demo` | Comando para cargar un «Gimnasio Demo». Guía: `docs/datos-demo.md` de esa rama |

El #82 va después del 1: el selector de sucursal de su pantalla de Finanzas necesita la API de esta rama.

### `fix/finanzas-membresias`

1. Finanzas suma los pagos de membresía confirmados, en la categoría Membresía. Para el mismo periodo y sucursal da el mismo total que Reportes, y hay una prueba que lo exige. Los pagos se leen al consultar: no se copian a movimientos.
2. El formulario manual ya no ofrece «Membresía»: se cobra en Renovaciones y se contaría dos veces.
3. Las fechas salen con la hora del gimnasio y su desfase (`2026-12-20T20:15:00-06:00`) en Renovaciones, facturas, transferencias, asistencias, notificaciones y pagos de la app. La app instalada lee los mismos dígitos, así que muestra la hora correcta sin actualizarse.

## Orden que hay que respetar

1. Antes de sincronizar el fork: respaldo en Neon.
2. La API tiene que estar en producción antes de repartir la app nueva: el chat y la pantalla «Entrenar» (V25) la necesitan.

## Hecho

- #79, Finanzas: pantalla propia, balance por categoría que cuadra y fecha de pago real en los pedidos de la app.
- #76 y #78: suscripciones de los gimnasios (V29), panel de plataforma nuevo y aviso al dueño. Los gimnasios que ya existían quedan sin cobro. Reglas en `docs/plan-suscripciones.md`.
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

- Suscripciones: falta probarlas en un celular.
- Textos legales del #80: son un borrador y lo dicen. Falta el definitivo.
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
- En Inventario, a 390 px, un «Valor del Inventario» de cinco cifras se parte en varias líneas.

### Detalles menores que quedaron de finanzas

- Si alguien anotó a mano una «Membresía» que también se cobró en Renovaciones, ahora se cuenta dos veces en Finanzas; en Reportes ya pasaba. No se cambiaron datos viejos.
- Los movimientos anotados a mano antes de esta rama no tienen sucursal: al elegir una, no salen, igual que en Reportes.
- El peso que el socio registra en Progreso (`ControlBiometricoResponse`) y la fecha de asignación de una rutina siguen en hora del servidor: después de las 6 de la tarde se ven con el día siguiente.
- Si se borra la sucursal elegida, Finanzas sale en cero hasta elegir otra; el selector avisa que ya no está en la lista.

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

1. Mergear en el orden de la tabla y sincronizar producción.
2. Probar en un celular la app: «Entrenar» (#70), el chat y el mensaje de suspensión.
3. Entrenamiento, PR 6.

## Cómo se trabaja

- Una rama y un PR por bloque, con pruebas escritas antes que el código y una revisión independiente antes de abrir el PR.
- Nadie hace push a `main`; los PR los revisa y mergea Gabo.
- Ninguna clave, correo personal ni contraseña en el repositorio: es público.
- Cómo compilar y probar: `docs/DEVELOPMENT.md`. Migraciones: `docs/MIGRACIONES.md`.
