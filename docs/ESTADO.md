# Estado del trabajo

Actualizado: 21-dic-2026. Resumen para retomar el trabajo desde cero. El detalle está en cada plan.

## Dónde estamos

`main` está en `0289681a`. Los PR #61 a #67 están mergeados. Hay dos ramas en curso, sin PR abierto todavía.

| Trabajo | Plan | Estado |
|---|---|---|
| Separar el superadmin de plataforma del administrador | `docs/plan-superadmin-plataforma.md` | PR 1 y 2 mergeados. PR 3 a medias. Falta el PR 4 |
| Registro de entrenamiento del socio | `docs/plan-registro-entrenamiento.md` | PR 1 a 3 mergeados. PR 4 en curso. Falta el PR 6 |

## Ramas en curso

### `feat/superadmin-fuera-del-gimnasio` (roles, PR 3)

**No está lista para mergear.** La tarea 6 está programada y subida; la 7 solo tiene las pruebas.

- **Hecho, tarea 6:** `CuentaPlataformaInicial`, `Usuario.nombreRol()`, protección de la cuenta superadmin, variable en `render.yaml` y pasos manuales en `docs/DEVELOPMENT.md` (ese SQL no se ha ejecutado). Se agregó el resultado `INACTIVA`, que el plan describe pero no nombra.
- **Escrito y en rojo, tarea 7:** `SuperadminFueraDelGimnasioTest` (3 de 4) y `FronteraPlataformaIntegracionTest` (4 de 8).
- **Rotas por la tarea 6, hay que adaptarlas en la 7:** el registro en `AislamientoGimnasiosIntegracionTest` (usa `/api/gimnasios`) y `PlataformaGimnasiosIntegracionTest.nadieSuspendeLaPlataformaNiElGimnasioDeSuPropiaSesion`.
- La suite completa no se ha corrido con estos cambios. Antes de empezar daba 707 pruebas, 0 fallos y 18 omitidas.

Falta de la tarea 7:

1. `SecurityConfig`: `anyRequest()` con sesión y sin rol SUPERADMIN. Quitar SUPERADMIN de los `@PreAuthorize` y de `CuentaBancariaController` e `InventarioController`.
2. Una cuenta de la plataforma que no sea SUPERADMIN no entra ni conserva sesión. Hacerlo en `UserDetailsImpl.isEnabled()` cubre el login y el filtro a la vez.
3. Quitar el acceso raíz de `JwtAuthenticationFilter`, `TenantContext` y `TenantIdentifierResolver`, adaptar `TenantContextTest` y corregir los comentarios que lo mencionan.
4. Borrar `GimnasioController`, `RegistroGimnasioService.registrar`, el `password` de `RegistroGimnasioRequest`, `findByEsPlataformaFalse` y la regla de no suspender el gimnasio propio.
5. Pasar `CriteriosSprint2Test` de 200 a 403, quitar `LoginPlataformaIntegracionTest.noSaleEnElListadoDeGimnasiosDeHoy`, y actualizar `criterios-aceptacion.yml` y `docs/REVISION_DISCREPANCIAS.md`.
6. Suite completa, revisión independiente y PR. Su descripción empieza con «No sincronices el fork hasta mergear también el PR 4».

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

- Roles: terminar el PR 3 y hacer el PR 4 `feat/plataforma-web`, desde la rama del PR 3.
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

1. Terminar la tarea 7 en `feat/superadmin-fuera-del-gimnasio`, con la lista de arriba.
2. Terminar `feat/app-entrenar`, con su lista, revisarla y abrir su PR.
3. Roles, PR 4.

## Cómo se trabaja

- Una rama y un PR por bloque, con pruebas escritas antes que el código y una revisión independiente antes de abrir el PR.
- Nadie hace push a `main`; los PR los revisa y mergea Gabo.
- Ninguna clave, correo personal ni contraseña en el repositorio: es público.
- Cómo compilar y probar: `docs/DEVELOPMENT.md`. Migraciones: `docs/MIGRACIONES.md`.
