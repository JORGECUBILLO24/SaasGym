# Estado del trabajo

Actualizado: 21-dic-2026. Resumen para retomar el trabajo desde cero. El detalle está en cada plan.

## Dónde estamos

`main` está en `f254f298`. Los PR #61 a #71 están mergeados. #68 y #69 ya están en producción, confirmado por el dueño. Las ramas en curso están abajo.

| Trabajo | Plan | Estado |
|---|---|---|
| Separar el superadmin de plataforma del administrador | `docs/plan-superadmin-plataforma.md` | Terminado: los 4 PR están en `main` y en producción |
| Registro de entrenamiento del socio | `docs/plan-registro-entrenamiento.md` | PR 1 a 4 mergeados. **Falta probar la app (#70) en un celular.** Falta el PR 6 |
| Web sin datos falsos, legible y con pie completo | Encargo del 21-dic-2026, tres PR | #71 mergeado. #72 y #73 abiertos |

## Ramas en curso

### `fix/ux-web` (web, #72)

- Configuración pierde «Borrar Historial de Asistencias» y «Cierre automático», que no hacían nada.
- Los botones respetan su tamaño de letra: `font:inherit` estaba fuera de las capas de Tailwind. Los campos siguen en 16 px en pantallas táctiles por el zoom del iPhone.
- Diálogo propio (`DialogoConfirmar`) en vez de las ventanas del navegador, tildes, estados con su color, mínimo de 12 px y etiquetas en los campos.
- Borde de los campos: neutro en reposo, color del gimnasio al enfocar y rojo solo con error (`aria-invalid`). Las tarjetas que no se presionan ya no cambian con el mouse.
- Ya tiene `main` unido. 277 pruebas sin fallos. Revisado con datos simulados; falta un iPhone real.
- **Espera una decisión:** la descripción del PR lista los controles sin efecto y las cifras que la API no envía. No se quitaron.

### `feat/pie-publico` (web, #73)

Pie de la portada con descripción, enlaces a sus secciones, acceso para gimnasios y copyright. El contacto sale de Configuración y no aparece si falta o es el de ejemplo. 221 pruebas sin fallos. Unido en local con #72, las 284 pruebas pasan.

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
2. #72 y #73 son independientes: se pueden mergear en cualquier orden.

## Hecho

- Web, Mi perfil del administrador (#71): muestra solo datos reales.
- Roles, PR 3 y 4 (#68 y #69): el superadmin queda fuera de los gimnasios y tiene su panel en `/plataforma`, con entrada en `/plataforma/acceso`.
- Roles, PR 1 (#64): el administrador edita la marca de su gimnasio; el último administrador activo no se puede quitar.
- Entrenamiento, PR 1 (#62): editar una rutina ya no borra los ejercicios completados.
- Seguridad (#61): la API no arranca sin secretos propios fuera del perfil `local`; cambiar el correo propio pide la contraseña.
- Spring Boot 4.0.11 (#63).

## Pendiente

- Web: revisar y mergear #72 y #73, y decidir qué hacer con la lista de controles sin efecto de #72.
- Entrenamiento: probar #70 en un celular, y programar el PR 6 `feat/app-record-historial`. El PR 5 (descanso en segundo plano) quedó fuera de alcance.
- Roles: confirmar que se completaron los pasos de la sección 7 de su plan, incluida la variable `PLATAFORMA_ADMIN_EMAIL` en Render.
- El soporte abierto de Spring Boot 4.0.x termina el 31-dic-2026: planear el paso a 4.1.x.

### Detalles menores que quedaron de los PR de la web

- Con un color de gimnasio muy claro, la letra blanca de los botones no se lee. Ya pasaba antes.
- Los diálogos de contraseña de Personal y de Socios, y los de Horario, no usan el control de foco nuevo.
- En Mi perfil del administrador, «Las contraseñas nuevas no coinciden» no marca el campo.
- La API no dice qué campo falló al guardar, así que esos errores salen como mensaje general.
- La API redacta algunos mensajes sin tildes, como «La cuenta del socio esta desactivada». Se corrigen en la API.
- La factura imprime el teléfono de ejemplo si el gimnasio no configuró el suyo.
- `configuracionApp.js` conserva cinco claves que nadie usa: `emailAlerts`, `smsAlerts`, `dailyReports`, `twoFactor` y `sessionTimeout`.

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

1. Revisar y mergear #72 y #73.
2. Probar la app en un celular con los pasos que trae #70.
3. Entrenamiento, PR 6.

## Cómo se trabaja

- Una rama y un PR por bloque, con pruebas escritas antes que el código y una revisión independiente antes de abrir el PR.
- Nadie hace push a `main`; los PR los revisa y mergea Gabo.
- Ninguna clave, correo personal ni contraseña en el repositorio: es público.
- Cómo compilar y probar: `docs/DEVELOPMENT.md`. Migraciones: `docs/MIGRACIONES.md`.
