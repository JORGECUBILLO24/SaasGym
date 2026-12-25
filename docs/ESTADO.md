# Estado del trabajo

Actualizado: 24-dic-2026. Resumen para retomar el trabajo desde cero. El detalle está en cada plan.

## Dónde estamos

`main` tiene el #99, el #100 y el #101, y producción está en la V34, confirmado en el log de Render del 23-dic a las 23:36. Antes se hizo un respaldo en Neon.

La app 1.2 ya se probó en un teléfono físico: entrenar sin internet y subir al reconectar funcionó.

Abiertos, en este orden de merge:

1. #102 (API y web): el mismo ejercicio en dos días de una rutina. Trae la V35.
2. #104 (app 1.3): espera al servidor dormido, deslizar para recargar y avance por día.

Falta:

- Probar el APK 1.3 en un teléfono físico. Está en el borrador `apk-prueba` del fork; no se publica.
- Crear la etiqueta v1.0.

La próxima migración libre es la V37.

## Orden que hay que respetar

1. Antes de sincronizar el fork: respaldo en Neon.
2. La API tiene que estar en producción antes de repartir la app nueva: el chat y la pantalla «Entrenar» (V25) la necesitan.

## Hecho

- #104, app 1.3: con la API dormida espera y carga sola; no presenta como dato lo que no cargó; un ejercicio en dos días se marca y avanza por separado; se desliza para recargar.
- #102: el mismo ejercicio puede ir en dos días de una rutina, cada día cuenta aparte y «Copiar este día a» avisa lo que omite (V35).
- #101: la factura de membresía ya no repite «Membresía» en el concepto.
- Funciones de la app por membresía (V36): cada plan abre o no Comidas y la foto del estado físico, y lo decide el administrador en Membresías → Planes. La API lo exige y la app lo muestra con candado. Los planes que ya existían las conservan; los nuevos nacen sin ellas.
- #100, app 1.2 tras probarla en un teléfono: texto legible en oscuro, espera del servidor dormido, «Entrenar» con movimiento y calorías como estimación.
- #99, tras probar la web en un teléfono: reintentar un envío no lo duplica, «Quitar rutina», ejercicios y facturas corregidos y regla de bajo peso (V32 a V34).
- #98, detalles para la 1.0: fecha del peso y de las rutinas con la hora del gimnasio; letra oscura sobre colores claros; aviso propio de gimnasio no disponible; mensajes de recepción, de entrada sin socio y al borrar algo que no existe; gimnasio en prueba sin «C$ 0.00», plurales y tildes; `docs/ARCHITECTURE.md` al día.
- #97: README para la 1.0. #96: errores de la prueba completa del 23-dic. #95: el dueño edita la página pública de su gimnasio (V31). #94: animaciones de ejercicios con licencia CC0 (V30). #93: barra de abajo de la app con el QR que sobresale.
- Finanzas suma los pagos de membresía confirmados y las fechas salen con la hora del gimnasio.
- #90 a #92: los 10 fallos de la app vistos en el emulador, un solo logo y detalles del diseño anterior en la portada y el acceso.
- #80 a #89: endurecimiento de la API, finanzas con membresías, datos de demostración, pies y portada con fotos, videos y la app real.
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

## Para enero

### Función nueva

- Cerrar caja: hay balance y movimientos, pero no un cierre.
- Volver a abrir, imprimir y descargar una factura ya emitida (membresía y productos).
- Anular una venta con motivo, devolviendo el stock.

### Caché y Redis

- Guardar en la memoria de la API la biblioteca de ejercicios y la configuración de cada gimnasio, que se leen de la base en cada pedido. Con la clave por gimnasio y limpiando al editar. Sin Redis mientras haya una sola instancia.
- Redis entra al pasar a dos o más instancias: sesiones del QR (la opción ya existe, ver `docs/ARCHITECTURE.md`), esos datos en memoria, chat al instante y que las tareas programadas corran una sola vez.
- Las claves de envío (`Idempotency-Key`) se quedan en PostgreSQL, en la misma transacción que el cobro. No moverlas a Redis.

### Pendiente

- Probar en un celular el chat, las suscripciones y el mensaje de suspensión.
- El formulario de rutina de la app guarda «Definición» con tilde; la web y la API guardan «Definicion», así que en la web esa rutina no queda con su tipo elegido.
- El historial de `main` en GitHub se reescribió (solo cambiaron mensajes de commit). El `main` del fork sigue con el historial anterior: la próxima sincronización no es un avance directo.
- Textos legales (Privacidad, Términos y Cookies): son un borrador sin publicar; en los pies se ven sin enlace y sus direcciones llevan al inicio. Cuando los revise un abogado se activan con `LEGALES_ACTIVAS = true` en `SpartanGymWeb/src/utils/marcaProducto.js`.
- Ver la web en un iPhone real (#72).
- Entrenamiento: programar el PR 6 `feat/app-record-historial`. El PR 5 (descanso en segundo plano) quedó fuera de alcance.
- Roles: confirmar que se completaron los pasos de la sección 7 de su plan, incluida la variable `PLATAFORMA_ADMIN_EMAIL` en Render.
- Spring Boot: el soporte abierto de 4.0.x termina el 31-dic-2026, así que en enero ya estará vencido. Planear el paso a 4.1.x.
- `lintDebug` de la app marca 2 errores: `AvisosUi.kt` y `RutinaPorDiasTest.kt`. El CI no lo ejecuta.
- El horario de una sucursal nueva no llena el horario general del gimnasio; se define en Configuración → Horario.
- La biblioteca de ejercicios es común: lo que agrega el administrador o un entrenador de un gimnasio lo ven todos.
- «Sin membresia» sigue sin tilde en la API porque la web compara ese texto (`utils/textos.js` lo corrige al mostrarlo). Los mensajes del log de la API tampoco se tocaron.

### Sin probar

En la prueba completa del 23-dic no se pudo probar: producción, Redis en local, Google, correo por Brevo ni un teléfono físico. Después, la web y el APK anterior se probaron en un teléfono; de ahí salieron el #99 y el #100.

### Límites de la app que quedan a propósito

- El avance a medias de un ejercicio cuenta las series guardadas en ese celular. La web y la API siguen contando ejercicios completos.
- La app no manda notificaciones del teléfono. Los avisos se abren con la campana de Inicio.
- Sin conexión, Perfil no guarda los datos de la cuenta: salen como «—».
- Con un ejercicio en dos días, marcar el de un día que aún no llega guarda la fecha de ese día.
- La app 1.2 instalada muestra marcados los dos días justo después de marcar uno, hasta recargar.
- «Entrenar sin conexión», con la sesión vencida, se comprobó con pruebas y no en el emulador.

### Detalles menores que quedaron de los PR de la web

- Los diálogos de contraseña de Personal y de Socios, y los de Horario, no usan el control de foco nuevo.
- La API no dice qué campo falló al guardar, así que esos errores salen como mensaje general.
- En el inicio de recepción, la columna «Membresía» de los pagos siempre dice «Pago registrado» y «Vencimientos» no pasa de 8: es lo que manda la API.
- Un teléfono real que termine en siete ceros se toma por uno de ejemplo y no se muestra.
- En el inicio del administrador, a 820 px se corta un monto de cuatro cifras en «Ingresos mes».

### Detalles menores que quedaron de finanzas

- Si alguien anotó a mano una «Membresía» que también se cobró en Renovaciones, ahora se cuenta dos veces en Finanzas; en Reportes ya pasaba. No se cambiaron datos viejos.
- Los movimientos anotados a mano antes de esta rama no tienen sucursal: al elegir una, no salen, igual que en Reportes.
- Si se borra la sucursal elegida, Finanzas sale en cero hasta elegir otra; el selector avisa que ya no está en la lista.

### Detalles menores que quedaron del chat (#75 y #77)

- Si se abre el primer chat de un socio dos veces a la vez, una de las dos puede dar un error 409; al reintentar funciona.
- Al crear una rutina, un entrenador desactivado que conserva el rol todavía puede quedar asignado.

### Detalles menores que quedaron del PR 1 de roles

- Un gimnasio sin nombre guardado en su configuración ve el campo vacío, no el nombre con que se registró.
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

### Avisos para los próximos PR de entrenamiento

**PR 6, `feat/app-record-historial`:** al paginar el historial, pedir desde el día siguiente a la última fecha y descartar repetidas.

**Fallo anterior, sin corregir:** desmarcar un ejercicio que se marcó otro día y ya subió no lo quita, porque la API borra solo el check de esa fecha.

## Cómo se trabaja

- Una rama y un PR por bloque, con pruebas escritas antes que el código y una revisión independiente antes de abrir el PR.
- Nadie hace push a `main`; los PR los revisa y mergea Gabo.
- Ninguna clave, correo personal ni contraseña en el repositorio: es público.
- Cómo compilar y probar: `docs/DEVELOPMENT.md`. Migraciones: `docs/MIGRACIONES.md`.
