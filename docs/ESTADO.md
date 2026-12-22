# Estado del trabajo

Actualizado: 21-dic-2026. Resumen para retomar el trabajo desde cero. El detalle está en cada plan.

## Dónde estamos

`main` está en `0289681a`. Los PR #61 a #67 están mergeados. Las ramas en curso están abajo.

| Trabajo | Plan | Estado |
|---|---|---|
| Separar el superadmin de plataforma del administrador | `docs/plan-superadmin-plataforma.md` | PR 1 y 2 mergeados. PR 3 y 4 en borrador, pendientes de revisión |
| Registro de entrenamiento del socio | `docs/plan-registro-entrenamiento.md` | PR 1 a 3 mergeados. PR 4 en curso. Falta el PR 6 |

## Ramas en curso

### `feat/superadmin-fuera-del-gimnasio` (roles, PR 3)

Tareas 6 y 7 programadas: 735 pruebas, 0 fallos y 18 omitidas. PR en borrador hasta tener su revisión independiente. **Al mergearlo no se sincroniza el fork:** se espera al PR 4.

- Se comprobó además con la API arrancada de verdad: sin superadmin, creando la cuenta y en un segundo arranque. El SQL de `docs/DEVELOPMENT.md` se ejecutó en una base de prueba.
- Se agregó el resultado `INACTIVA`, que el plan describe pero no nombra.
- `/api/gimnasios` ya no existe: hasta el PR 4 la web no puede registrar gimnasios.

### `feat/plataforma-web` (roles, PR 4)

Tareas 8 y 9 programadas: 203 pruebas de la web, lint, tipos y compilación sin fallos. Sale de la rama del PR 3 y va **después** de él. PR en borrador hasta tener su revisión independiente.

- Revisado en pantalla con datos simulados: tema claro y oscuro, 1280 y 360 px. No se probó contra la API real con una cuenta de plataforma.
- `/admin/gimnasios` ya no existe. El panel está en `/plataforma` y su entrada en `/plataforma/acceso`.

### `feat/app-entrenar` (entrenamiento, PR 4)

**No está lista para mergear.** En `d445836e` está la base sin interfaz: 240 pruebas unitarias sin fallos y `assembleDebug` compila. No se probó en un celular.

- **Hecho:** kg/lb, precarga, descanso, Room versión 2 con migración a mano, registro y subida de series con reintentos, `ID_NO_DISPONIBLE`, limpieza por cuenta, `subirTodo()` y `EntrenarViewModel`.
- **Desvío del plan:** con `ID_NO_DISPONIBLE` la serie siempre estrena id; la sesión, solo si la API no la confirmó como del socio.

Falta:

1. Crear `ui/screen/PantallaEntrenar.kt` sobre `EntrenarViewModel`: pregunta de kg/lb, controles, descanso con vibración, pantalla encendida, TalkBack y estado de la subida.
2. Botón «Entrenar» en la rutina y llamar a `actualizarResumen`, que hoy nadie llama.
3. `MainActivity` y `Reapertura.kt`: seguir entrenando si vence la sesión y «Entrenar sin conexión» en el login.
4. Diálogo «Subir y cerrar / Cerrar igual / Cancelar». `TextosSubida.kt` llama «checks» también a las series.
5. `versionCode` 3, `assembleRelease`, revisión independiente y PR con los pasos para el celular.

Puntos débiles conocidos:

- Si el resumen llega después de subir la primera serie, «la vez pasada» sale vacía ese día.
- Si la API de series falla, los checks de esos ejercicios esperan con ellas.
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

- Roles: revisión de los PR 3 y 4.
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

1. Revisión independiente de los PR 3 y 4 de roles.
2. Terminar `feat/app-entrenar`, con su lista, revisarla y abrir su PR.
3. Producción: sección 7 de `docs/plan-superadmin-plataforma.md`, con los PR 3 y 4 ya mergeados.

## Cómo se trabaja

- Una rama y un PR por bloque, con pruebas escritas antes que el código y una revisión independiente antes de abrir el PR.
- Nadie hace push a `main`; los PR los revisa y mergea Gabo.
- Ninguna clave, correo personal ni contraseña en el repositorio: es público.
- Cómo compilar y probar: `docs/DEVELOPMENT.md`. Migraciones: `docs/MIGRACIONES.md`.
