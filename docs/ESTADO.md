# Estado del trabajo

Actualizado: 21-dic-2026. Resumen para retomar el trabajo desde cero. El detalle está en cada plan.

## Dónde estamos

`main` está en `a00941ed`. Los PR #61 a #73 están mergeados. #68 y #69 ya están en producción, confirmado por el dueño. La rama en curso está abajo.

| Trabajo | Plan | Estado |
|---|---|---|
| Separar el superadmin de plataforma del administrador | `docs/plan-superadmin-plataforma.md` | Terminado: los 4 PR están en `main` y en producción |
| Registro de entrenamiento del socio | `docs/plan-registro-entrenamiento.md` | PR 1 a 4 mergeados. **Falta probar la app (#70) en un celular.** Falta el PR 6 |
| Web sin datos falsos, legible y con pie completo | Encargo del 21-dic-2026, cuatro PR | #71, #72 y #73 mergeados. Falta `fix/web-datos-reales` |

## Rama en curso

### `fix/web-datos-reales` (web, #74)

- Recepción: «Total recaudado» y «Últimos 8 pagos» suman solo pagos confirmados. Los pendientes salen aparte en Pagos, con su monto.
- Asistencias filtra por Permitido y Denegado sin dejar registros fuera; cada fila conserva el motivo real.
- Las facturas no imprimen el correo ni el teléfono que falte o sea de ejemplo (`utils/contacto.js`, el mismo filtro del pie de la portada).
- Fuera las cifras y los textos fijos de la lista que traía #72: 23 filas.
- La web ya no trae `emailAlerts`, `smsAlerts`, `dailyReports`, `twoFactor` ni `sessionTimeout`. Si están en la base, se reenvían iguales al guardar.
- 357 pruebas sin fallos. Revisado con datos simulados, no contra la API real.

## En `main`, sin probar en un celular

### `feat/app-entrenar` (entrenamiento, PR 4, #70)

Pantalla «Entrenar» completa: series, kg/lb, descanso, entrenar sin conexión y «Subir y cerrar». El PR dice qué se probó y trae los pasos para el celular. 276 pruebas sin fallos. **No repartir la app antes de probarla en un celular ni antes de que la API de series esté en producción.**

Desvíos del plan: pesos con punto («42.5 kg»), vibración del sistema sin permiso nuevo, y con `ID_NO_DISPONIBLE` la sesión estrena id solo si la API no la había confirmado.

Puntos débiles conocidos:

- La migración de Room 1→2 se probó en la computadora, no actualizando un APK real.
- Con dos sesiones el mismo día, «la vez pasada» puede no ser la primera de ese día: la API la excluye.
- Si las series suben un día después de desmarcar un ejercicio, la API podría volver a marcarlo.
- Con la sesión vencida, «Entrenar sin conexión» muestra las rutinas a quien tenga el celular. Se quita cerrando sesión.
- `assembleDebugAndroidTest` no compila: `AvisosScreenInstrumentedTest.kt:71` usa `BarraNavegacion`, que no existe. Según el informe de esa rama, ya fallaba en `main`.

## Orden que hay que respetar

1. La API de series (#66, V25) tiene que estar en producción antes de repartir la app con la pantalla de entrenamiento (#70). Está en `main`; confirmar que también llegó a producción.

## Hecho

- Web, pie de la portada (#73): descripción, secciones, acceso para gimnasios y contacto real.
- Web, legibilidad (#72): diálogo propio, tildes, estados con su color, etiquetas, contraste y borde de los campos. Falta verla en un iPhone real.
- Web, Mi perfil del administrador (#71): muestra solo datos reales.
- Roles, PR 3 y 4 (#68 y #69): el superadmin queda fuera de los gimnasios y tiene su panel en `/plataforma`, con entrada en `/plataforma/acceso`.
- Roles, PR 1 (#64): el administrador edita la marca de su gimnasio; el último administrador activo no se puede quitar.
- Entrenamiento, PR 1 (#62): editar una rutina ya no borra los ejercicios completados.
- Seguridad (#61): la API no arranca sin secretos propios fuera del perfil `local`; cambiar el correo propio pide la contraseña.
- Spring Boot 4.0.11 (#63).

## Pendiente

- Web: revisar y mergear #74.
- Entrenamiento: probar #70 en un celular, y programar el PR 6 `feat/app-record-historial`. El PR 5 (descanso en segundo plano) quedó fuera de alcance.
- Roles: confirmar que se completaron los pasos de la sección 7 de su plan, incluida la variable `PLATAFORMA_ADMIN_EMAIL` en Render.
- El soporte abierto de Spring Boot 4.0.x termina el 31-dic-2026: planear el paso a 4.1.x.

### Detalles menores que quedaron de los PR de la web

- Con un color de gimnasio muy claro, la letra blanca de los botones no se lee. Ya pasaba antes.
- Los diálogos de contraseña de Personal y de Socios, y los de Horario, no usan el control de foco nuevo.
- La API no dice qué campo falló al guardar, así que esos errores salen como mensaje general.
- La API redacta algunos mensajes sin tildes, como «La cuenta del socio esta desactivada». Se corrigen en la API.
- El PDF de Reportes imprime el correo de la configuración aunque sea el de ejemplo.
- En el inicio de recepción, la columna «Membresía» de los pagos siempre dice «Pago registrado» y «Vencimientos» no pasa de 8: es lo que manda la API.
- El historial de Pagos no dice qué pago está pendiente.
- Un teléfono real que termine en siete ceros se toma por uno de ejemplo y no se muestra.
- En el inicio del administrador, a 820 px se corta un monto de cuatro cifras en «Ingresos mes».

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

### Avisos para los próximos PR de entrenamiento

**PR 6, `feat/app-record-historial`:** al paginar el historial, pedir desde el día siguiente a la última fecha y descartar repetidas.

**Fallo anterior, sin corregir:** desmarcar un ejercicio que se marcó otro día y ya subió no lo quita, porque la API borra solo el check de esa fecha.

## Siguiente paso

1. Revisar y mergear #74.
2. Probar la app en un celular con los pasos que trae #70.
3. Entrenamiento, PR 6.

## Cómo se trabaja

- Una rama y un PR por bloque, con pruebas escritas antes que el código y una revisión independiente antes de abrir el PR.
- Nadie hace push a `main`; los PR los revisa y mergea Gabo.
- Ninguna clave, correo personal ni contraseña en el repositorio: es público.
- Cómo compilar y probar: `docs/DEVELOPMENT.md`. Migraciones: `docs/MIGRACIONES.md`.
