# Estado del trabajo

Actualizado: 21-dic-2026. Resumen para retomar el trabajo desde cero. El detalle está en cada plan.

## Dónde estamos

`main` está en `0289681a`. Los PR #61 a #67 están mergeados. Las ramas en curso están abajo.

| Trabajo | Plan | Estado |
|---|---|---|
| Separar el superadmin de plataforma del administrador | `docs/plan-superadmin-plataforma.md` | PR 1 y 2 mergeados. PR 3 (#68) y 4 (#69) revisados, listos para mergear en ese orden |
| Registro de entrenamiento del socio | `docs/plan-registro-entrenamiento.md` | PR 1 a 3 mergeados. PR 4 (#70) revisado, falta probarlo en un celular. Falta el PR 6 |

## Ramas en curso

### `feat/superadmin-fuera-del-gimnasio` (roles, PR 3, #68)

Tareas 6 y 7 programadas: 735 pruebas, 0 fallos y 18 omitidas. La revisión independiente no encontró defectos. **Al mergearlo no se sincroniza el fork:** se espera al PR 4.

- Se comprobó además con la API arrancada de verdad: sin superadmin, creando la cuenta y en un segundo arranque. El SQL de `docs/DEVELOPMENT.md` se ejecutó en una base de prueba.
- Se agregó el resultado `INACTIVA`, que el plan describe pero no nombra.
- `/api/gimnasios` ya no existe: hasta el PR 4 la web no puede registrar gimnasios.

### `feat/plataforma-web` (roles, PR 4, #69)

Tareas 8 y 9 programadas: 203 pruebas de la web, lint, tipos y compilación sin fallos. Sale de la rama del PR 3 y va **después** de él. La revisión independiente no encontró nada grave; lo menor está en «Pendiente».

- Revisado en pantalla con datos simulados: tema claro y oscuro, 1280 y 360 px. No se probó contra la API real con una cuenta de plataforma.
- `/admin/gimnasios` ya no existe. El panel está en `/plataforma` y su entrada en `/plataforma/acceso`.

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

1. `feat/plataforma-api` (V24) se mergea y llega a producción **antes** que `feat/api-registro-series` (V25), o junto con ella. Si V25 corre primero, Flyway rechaza V24 y la API no arranca.
2. Los PR 3 y 4 de roles llegan **juntos** a producción: no sincronizar el fork hasta tener los dos mergeados.
3. La API de series tiene que estar en producción antes de repartir la app con la pantalla de entrenamiento (PR 4 de ese plan).

## Hecho

- Roles, PR 1 (#64): el administrador edita la marca de su gimnasio; el último administrador activo no se puede quitar.
- Entrenamiento, PR 1 (#62): editar una rutina ya no borra los ejercicios completados.
- Seguridad (#61): la API no arranca sin secretos propios fuera del perfil `local`; cambiar el correo propio pide la contraseña.
- Spring Boot 4.0.11 (#63).

## Pendiente

- Roles: mergear los PR 3 y 4.
- Entrenamiento: probar en un celular el PR 4, y programar el PR 6 `feat/app-record-historial`. El PR 5 (descanso en segundo plano) quedó fuera de alcance.
- Antes de desplegar los PR 3 y 4 de roles: variable `PLATAFORMA_ADMIN_EMAIL` en Render y los pasos de la sección 7 de su plan.
- El soporte abierto de Spring Boot 4.0.x termina el 31-dic-2026: planear el paso a 4.1.x.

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

Los avisos para los PR 3 y 4 de roles están dentro de su plan, en las tareas 6, 7 y 8.

## Siguiente paso

1. Producción: sección 7 de `docs/plan-superadmin-plataforma.md`, que incluye mergear #68 y después #69.
2. Probar el PR #70 en un celular con los pasos que trae.
3. Entrenamiento, PR 6.

## Cómo se trabaja

- Una rama y un PR por bloque, con pruebas escritas antes que el código y una revisión independiente antes de abrir el PR.
- Nadie hace push a `main`; los PR los revisa y mergea Gabo.
- Ninguna clave, correo personal ni contraseña en el repositorio: es público.
- Cómo compilar y probar: `docs/DEVELOPMENT.md`. Migraciones: `docs/MIGRACIONES.md`.
