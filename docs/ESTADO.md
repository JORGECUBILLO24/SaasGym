# Estado del trabajo

Actualizado: 21-dic-2026. Resumen para retomar el trabajo desde cero. El detalle está en cada plan.

## Dónde estamos

`main` está en `791b7936`. Los PR #61 a #64 están mergeados.

| Trabajo | Plan | Estado |
|---|---|---|
| Separar el superadmin de plataforma del administrador | `docs/plan-superadmin-plataforma.md` | PR 1 mergeado (#64). PR 2 abierto (#65). Faltan PR 3 y 4 |
| Registro de entrenamiento del socio | `docs/plan-registro-entrenamiento.md` | PR 1 mergeado (#62). PR 2 y 3 abiertos (#66 y #67). Faltan PR 4 y 6 |

## Ramas abiertas

Las tres están programadas, con sus pruebas en verde y su revisión independiente hecha. Esperan la revisión y el merge de Gabo.

| PR | Rama | Contenido | Migración |
|---|---|---|---|
| #65 | `feat/plataforma-api` | Roles, PR 2: login de plataforma y `/api/plataforma/**` | V24 |
| #66 | `feat/api-registro-series` | Entrenamiento, PR 2: series, última vez, récord y marca automática | V25 |
| #67 | `feat/app-base-local` | Entrenamiento, PR 3: rutina sin conexión y checks que no se pierden | — |

### Qué falta en cada una

- **#65:** nada de código. Antes de usar los enlaces de acceso, comprobar en Render que `APP_WEB_RESET_PASSWORD_URL` es la dirección https de la web.
- **#66:** nada de código. Mergear después del #65 y con «Squash and merge» (el motivo está en su descripción). Los dos juntos pasan 707 pruebas. La corrección que salió de su revisión no pasó por una segunda revisión.
- **#67:** probarlo en un celular; los cinco pasos están en la descripción del PR. No depende de los otros dos. Las correcciones que salieron de su revisión no pasaron por una segunda revisión.

Los detalles menores de cada uno están en su descripción.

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

- Roles, PR 3 `feat/superadmin-fuera-del-gimnasio` y PR 4 `feat/plataforma-web`.
- Entrenamiento, PR 4 `feat/app-entrenar` y PR 6 `feat/app-record-historial`. El PR 5 (descanso en segundo plano) quedó fuera de alcance.
- Antes de desplegar los PR 3 y 4 de roles: variable `PLATAFORMA_ADMIN_EMAIL` en Render y los pasos de la sección 7 de su plan.
- El soporte abierto de Spring Boot 4.0.x termina el 31-dic-2026: planear el paso a 4.1.x.

### Detalles menores que quedaron del PR 1 de roles

- Un gimnasio sin nombre guardado en su configuración ve el campo vacío, no el nombre con que se registró.
- Dos gimnasios que piden el mismo nombre a la vez: uno se rechaza, pero el mensaje habla del correo.
- Se acepta un nombre hecho solo de espacios duros (U+00A0).
- Con tres cambios de personal casi simultáneos, un gimnasio podría quedarse sin administrador.
- Volver a guardar sin cambiar el nombre no corrige uno desfasado.

### Avisos para los próximos PR de entrenamiento

**PR 4, `feat/app-entrenar`:**
- Las tablas nuevas de la app van con una migración de Room a la versión 2. Nunca usar `fallbackToDestructiveMigration`: borraría lo pendiente de subir.
- `DatosLocales.ponerAlDia` borra y programa la subida; ahí se suman las series.
- `SessionStore.ultimaCuenta` sobrevive al vencimiento de la sesión y sirve para entrenar sin conexión. Hoy `quedoSinSesion` (`Reapertura.kt`) manda al inicio a quien no tiene sesión.
- Falta la opción «Subir y cerrar» al cerrar sesión; hoy el aviso solo dice cuántos checks faltan.
- Si la API responde `ID_NO_DISPONIBLE`, generar otro id para la serie y también para la sesión.

**PR 6, `feat/app-record-historial`:** al paginar el historial, pedir desde el día siguiente a la última fecha y descartar repetidas.

**Fallo anterior, sin corregir:** desmarcar un ejercicio que se marcó otro día y ya subió no lo quita, porque la API borra solo el check de esa fecha.

Los avisos para los PR 3 y 4 de roles están dentro de su plan, en las tareas 6, 7 y 8.

## Siguiente paso

1. Mergear el #65 y después el #66; luego sincronizar el fork.
2. Probar el #67 en un celular y mergearlo.
3. Roles, PR 3: rama `feat/superadmin-fuera-del-gimnasio` desde `main`, tareas 6 y 7 del plan. No empezarlo sin el visto bueno de Gabo.

## Cómo se trabaja

- Una rama y un PR por bloque, con pruebas escritas antes que el código y una revisión independiente antes de abrir el PR.
- Nadie hace push a `main`; los PR los revisa y mergea Gabo.
- Ninguna clave, correo personal ni contraseña en el repositorio: es público.
- Cómo compilar y probar: `docs/DEVELOPMENT.md`. Migraciones: `docs/MIGRACIONES.md`.
