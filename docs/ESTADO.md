# Estado del trabajo

Actualizado: 22-dic-2026. Resumen para retomar el trabajo desde cero. El detalle está en cada plan.

## Dónde estamos

`main` está en `5ef0bac8`, con los PR hasta el #75. **Producción no se sincroniza hasta que entre `fix/entregas-correcciones`:** el #75 trae V26 (mensajería) y V27 (moneda), y V27 sola deja a todos los gimnasios en córdobas.

| Trabajo | Rama | Estado |
|---|---|---|
| A. Correcciones del #75, con la V28 | `fix/entregas-correcciones` | PR #77, revisado y listo para mergear |
| B. Suscripciones de los gimnasios, API, con la V29 | `feat/suscripciones-api` (#76, borrador) | Revisado, sin nada grave; corrigiendo los detalles menores. Va **después** de A |
| C. Panel de plataforma nuevo y aviso al dueño | `feat/suscripciones-web` (#78, borrador), sale de B | Revisado; corregidos 3 fallos graves y los menores. Va **después** de B |
| Entrenamiento del socio | `docs/plan-registro-entrenamiento.md` | En `main` hasta el PR 4 (#70). Falta probarlo en un celular y el PR 6 |

## Ramas en curso

### `fix/entregas-correcciones` (A)

- **Moneda:** la V28 copia a `gimnasios.moneda` la que cada gimnasio tenía en su configuración. Sin moneda guardada, o con una que ya no se ofrece, queda NIO.
- **Chat:** la app pide lo nuevo desde el último mensaje de la otra persona; la API devuelve siempre los que siguen sin leer, y `POST /api/conversaciones/{id}/leido` exige la lista de mensajes que se mostraron en pantalla.
- **Entrenador:** solo se asigna a quien tiene el rol. Si alguien dejó de tenerlo, el socio ve que no tiene entrenador, y la próxima rutina de un entrenador real lo reemplaza.
- **No leídos:** el socio cuenta solo la conversación activa; la app consulta solo con sesión de socio o entrenador y empieza de cero en cada cuenta.
- **Web:** estado de cada pago en Recepción, y PDF de Reportes sin contacto de ejemplo.

De paso se corrigió que, al cambiar de entrenador por esa vía, abrir el chat daba un error 409.

### `feat/suscripciones-api` (B)

Las reglas y el contrato quedan en `docs/plan-suscripciones.md` de esa rama. Los gimnasios que ya existen quedan sin cobro: ninguno puede suspenderse al desplegar.

### `feat/suscripciones-web` (C)

Rehace `/plataforma` con identidad propia (neutro, un acento que no es rojo), lista en tabla, detalle en su propia ruta y aviso al dueño 7 días antes de vencer.

### `fix/finanzas` (después de C, desde `main`)

Encargo del 22-dic-2026. Lo hace un subagente (sonnet, esfuerzo high), con revisión independiente y PR. Sin empezar.

1. `/admin/finanzas` vuelve a ser su propia pantalla: balance, movimientos y cuentas para transferencias. Membresías > Renovaciones queda solo para renovar planes y ver esos pagos. Se conservan las pestañas del #75, y ningún enlace lleva al lugar equivocado.
2. «Balance por categoría» incluye todas las categorías que existan en los movimientos, también Venta de productos. Con una prueba: la suma de las categorías siempre es igual al balance neto.
3. Un pedido de la app entra como ingreso con la fecha en que se paga, no en la que se creó. Los movimientos viejos no se cambian.
4. Los negativos se ven «- US$ 165.00», no «US$ -165.00».

## Orden que hay que respetar

1. A (V28) se mergea antes que B (V29), y C después de B. Si la V29 llegara a producción sin la V28, Flyway rechazaría la V28 después y la API no arrancaría.
2. No sincronizar el fork con A sin mergear.
3. La API tiene que estar en producción antes de repartir la app nueva: el chat y la pantalla «Entrenar» (V25) la necesitan. Confirmar en el log de Render que la V25 ya está.

## Hecho

- #75: mensajería socio–entrenador (V26), moneda por gimnasio (V27) y pestañas en Membresías y Tienda. Se corrige en A.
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
