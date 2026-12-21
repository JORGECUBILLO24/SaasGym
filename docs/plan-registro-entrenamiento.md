# Plan: registro de entrenamiento del socio

Estado: **aprobado por Gabo el 21-dic-2026**, con las decisiones de abajo; no queda ningún punto abierto. Construido: el PR 1 (completados, migración `V23`). Los PR 2 y 3 se construyen **en paralelo** desde el 21-dic-2026, sin esperar a que termine el rediseño de roles. Escrito sobre `main` en `b93eaab3` (PR #60).

En las secciones 1 y 3, lo que lleva `archivo:línea` está comprobado leyendo el código de `b93eaab3`. El resto es propuesta. La falla de la sección 1.2 se reprodujo después, en el PR 1.

## Resumen

El socio abre su rutina en la app y toca **Entrenar**. Cada serie ya viene con el peso y las repeticiones de la vez pasada. Ajusta con + y −, toca **Guardar serie** y arranca el descanso. Todo se guarda primero en el celular y se sube cuando haya internet y la API esté despierta.

- **Base de datos:** dos tablas nuevas, `sesiones_entrenamiento` y `series_entrenamiento`. El peso se guarda siempre en kilos.
- **API:** un endpoint para subir series, que se puede reintentar sin duplicar; uno para leer la última vez y el récord; y uno para el historial de un ejercicio.
- **App:** base local, subida en segundo plano y la pantalla de entrenamiento. La web no cambia en esta versión.
- **Entrega:** cinco PR. Los de API se despliegan antes que los de la app.

Tres hallazgos cambian el trabajo:

1. **Editar una rutina borraba los "completados" del socio.** Cuando el entrenador guardaba cambios, se perdía el avance de la semana y todo el historial de esa rutina. **Corregido en el PR 1** (sección 1.2). Lo que se borró antes no se recupera.
2. **La racha no depende del "completado".** Sale solo de las asistencias, así que este cambio no la afecta.
3. **Sin conexión, hoy no se puede entrenar con la app.** La rutina no se guarda en el celular y, con la sesión vencida, la app exige volver a entrar. La sesión dura 24 horas por defecto.

### Decisiones tomadas (Gabo, 21-dic-2026)

| # | Tema | Decisión |
|---|---|---|
| 1 | Cardio, movilidad y estiramiento | Solo con el check de "completado", como hoy. Sin series. |
| 2 | Entrenar sin conexión con la sesión vencida | Sí, **solo con los datos de ese socio ya guardados en el celular**, que se borran al cerrar sesión o al entrar otra cuenta. |
| 3 | Completado | El ejercicio se marca al llegar a las series planeadas. El check manual se conserva. |
| 4 | Récord | El mayor peso y, si empata, más repeticiones. Las máquinas asistidas quedan sin récord. |
| 5 | Mancuernas | Se anota el peso de **una sola** mancuerna, y la app lo dice en pantalla. |
| 6 | Arreglo de los completados | Se hizo primero y aparte (PR 1). Los PR 2 y 3 van en paralelo con el rediseño de roles. |
| 7 | Series y checks sin subir al cerrar sesión o entrar otra cuenta | Se borra todo lo del socio **menos lo pendiente**, que queda oculto: no sirve para entrenar sin conexión, otra cuenta no lo ve ni lo sube, y se sube cuando vuelve su dueño (sección 9, opción B). |
| 8 | Aviso del descanso | **Solo con la app abierta.** Sin servicio, alarma, notificación ni permiso. |
| 9 | Kilos o libras | Se **pregunta la primera vez**, en vez de empezar en kilos. |

## 1. Qué existe hoy

Las rutas de la API parten de `SpartanGymAPI/src/main/java/ni/edu/uam/GimnasioAPI/`, las de la app de `SpartanGymApp/app/src/main/java/com/saasgym/app/` y las migraciones de `SpartanGymAPI/src/main/resources/db/migration/`.

### 1.1 Rutinas

- La tabla se llama **`detalle_rutinas`**, no `rutina_detalles`. Su clave es `(rutina_id, ejercicio_id)`, así que un ejercicio aparece **una sola vez por rutina** (`V1__esquema_inicial.sql:234-246`).
- Cada detalle tiene series, repeticiones, `peso_sugerido_kg DECIMAL(6,2)`, descanso, día de la semana y datos de cardio: velocidad, inclinación, duración y distancia (`models/RutinaDetalle.java:29-60`; `V1:474-494`).
- Los tipos son Fuerza, Cardio, Movilidad, Funcional y Estiramiento. La web pide series y repeticiones solo en Fuerza y Funcional; en los otros pide duración (`SpartanGymWeb/src/pages/Admin/sub_pages/Rutinas.jsx:23,38-44`).
- La app del entrenador manda series y repeticiones en **todos** los tipos; en un ejercicio nuevo parten de 3 × 12 (`ui/screen/PantallaEntrenador.kt:914-940`). Para saber si algo es cardio hay que mirar el tipo, no si trae repeticiones.
- El catálogo `ejercicios` es común a todos los gimnasios: no tiene `gimnasio_id` (`models/Ejercicio.java:17-65`). El id de un ejercicio sirve para seguir su historial aunque cambie la rutina.
- Una rutina global crea una copia por socio (`services/RutinaService.java:162-167`).
- No hay endpoint para borrar rutinas (`controllers/RutinaController.java:28-77`). Editar solo se hace desde la app del entrenador (`PantallaEntrenador.kt:1061`).

### 1.2 El "completado" actual

- El socio marca un ejercicio con `POST /api/rutinas/{rutinaId}/ejercicios/{ejercicioId}/completar`, exclusivo de `ROLE_SOCIO` (`RutinaController.java:67-77`). El servicio comprueba que la rutina sea suya y que el ejercicio esté en ella (`services/EjercicioCompletadoService.java:52-69`).
- Se guarda una fila por rutina, ejercicio y día (`V1:496-505`). El cuerpo acepta `fecha`; si falta, usa el hoy del gimnasio (`EjercicioCompletadoService.java:71`).
- El avance semanal son los ejercicios distintos marcados de lunes a domingo, entre los ejercicios de la rutina (`EjercicioCompletadoService.java:36-49`).
- Lo usan la lista de rutinas, el inicio del socio (`services/DashboardService.java:73-76`), la app del socio y la barra de avance del panel web (`Rutinas.jsx:707-710`).
- **No alimenta la racha.** `RachaService` cuenta días con entrada permitida al gimnasio (`services/RachaService.java:34-39,110-117`).

**Falla que había (corregida en el PR 1).** `actualizarRutina` vacía los detalles, hace `flush` y los crea de nuevo (`RutinaService.java:133-135`). `ejercicios_completados` apuntaba a esos detalles con `ON DELETE CASCADE` (`V1:502-503`), así que la base borraba también los completados. Se reprodujo con una prueba contra PostgreSQL: 6 completados antes de editar, 0 después. La migración `V23` cambió la relación (sección 3).

### 1.3 Pantallas

- **App:** la rutina se ve en `TabRutinas` y `DetalleRutinaUsuario`, con un check por ejercicio (`ui/screen/PantallaUsuario.kt:794,1118`). El check se pinta al instante y se revierte **sin avisar** si falla la red (`PantallaUsuario.kt:498-527`).
- **Web:** el socio no tiene pantallas de rutina; las rutas privadas son de administración y recepción (`SpartanGymWeb/src/App.jsx:117-165`). `rutinasSocio` está en `services/api.ts:663`, pero nadie la usa.

### 1.4 Almacenamiento y segundo plano en la app

| Pieza | Hoy | Consecuencia |
|---|---|---|
| Datos locales | Solo `SharedPreferences`, para sesión, gimnasio, marca y huella. | Hay que agregar Room. |
| Rutinas | En memoria (`PantallaUsuario.kt:254`). | Sin red no se ven: hay que guardarlas. |
| Segundo plano | Nada: ni WorkManager, ni servicios, ni notificaciones (`AndroidManifest.xml`). | Hay que agregar WorkManager para subir lo pendiente. |
| Arranque | `RetrofitClient.init` corre en `MainActivity` (`MainActivity.kt:29`) y no hay clase `Application`. | Una subida en segundo plano arrancaría sin token. Hay que crear la clase. |
| Sesión | Al abrir con el token vencido se borra todo, incluido el id del usuario (`network/SessionStore.kt:36-49`). Dura 24 h por defecto (`application.properties:53`). | Afecta a quien entrena sin red (decisión 2). |
| Error 401 | Borra el token y devuelve al login (`network/RetrofitClient.kt:67-71`; `MainActivity.kt:163-171`). | Sacaría al socio a mitad de una serie. |
| Respaldo de Android | Solo incluye `SharedPreferences` (`res/xml/backup_rules.xml`). | Room no se respalda: al desinstalar se pierde lo que no se subió. |
| Fechas | Sin `java.time`: la app admite Android 7 (`util/Fechas.kt:6-7`). | Los instantes se manejan en milisegundos y se envían en UTC. |

## 2. Tablas y endpoints

### 2.1 Tablas nuevas

La migración es la `V25` (la `V24` es del rediseño de roles). Ambas tablas llevan `gimnasio_id UUID NOT NULL`, con `@TenantId` en la entidad como el resto.

**`sesiones_entrenamiento`**: una ida a entrenar una rutina.

| Columna | Tipo | Notas |
|---|---|---|
| `id` | UUID, PK | Lo genera el celular. |
| `gimnasio_id` | UUID | FK a `gimnasios`. |
| `socio_id` | UUID | FK a `socios(usuario_id)`, `ON DELETE CASCADE`. Sale de la sesión, nunca del cuerpo. |
| `rutina_id` | UUID, admite nulo | FK a `rutinas`, `ON DELETE SET NULL`. |
| `rutina_nombre` | VARCHAR(140), admite nulo | Copia del nombre, para el historial. |
| `iniciada_en` | TIMESTAMPTZ | Instante de la primera serie. |
| `fecha` | DATE | Día del gimnasio. La calcula el servidor una sola vez. |
| `creada_en` | TIMESTAMPTZ | Cuándo llegó al servidor. |

Índice: `(gimnasio_id, socio_id, fecha DESC)`.

**`series_entrenamiento`**: una fila por serie.

| Columna | Tipo | Notas |
|---|---|---|
| `id` | UUID, PK | Lo genera el celular. Evita duplicados. |
| `gimnasio_id`, `socio_id` | UUID | Repetidos para filtrar sin unir tablas. |
| `sesion_id` | UUID | FK a la sesión, `ON DELETE CASCADE`. |
| `ejercicio_id` | INT | FK a `ejercicios`. **No** apunta a `detalle_rutinas`. |
| `numero` | SMALLINT | 1 a 50. |
| `peso_kg` | NUMERIC(6,2) | 0 a 1000. El 0 significa "sin peso". |
| `repeticiones` | SMALLINT | 1 a 500, el mismo tope de la app del entrenador. |
| `realizada_en` | TIMESTAMPTZ | Cuándo se hizo. |
| `revision` | INT | Empieza en 1 y sube con cada corrección. |
| `eliminada` | BOOLEAN | Borrado lógico. |
| `registrada_en`, `actualizada_en` | TIMESTAMPTZ | Del servidor. |

Índices: `(gimnasio_id, socio_id, ejercicio_id, realizada_en DESC)` y `(sesion_id)`.

No hay clave única por sesión, ejercicio y número. Si dos series chocaran en el número, una serie real quedaría sin poder subirse. La app las renumera al mostrarlas.

**`ejercicios`** gana la columna `peso_es_asistencia BOOLEAN NOT NULL DEFAULT FALSE`. Se marca en 8 máquinas asistidas de la biblioteca: códigos 0009, 0015, 0017, 0019, 0572, 1431, 1432 y 2364. En ellas más peso significa **más ayuda**, y el récord saldría al revés.

### 2.2 Kilos y libras

- La base guarda solo kilos, con 2 decimales. 1 lb = 0,45359237 kg, con redondeo de mitad hacia arriba.
- En libras se muestra 1 decimal; en kilos, hasta 2. Los ceros sobrantes no se ven.
- Calculé el viaje libras → kilos → libras para todos los valores de 0 a 2204,6 lb, de décima en décima: siempre vuelve el mismo número. Ejemplo: 45 lb → 20,41 kg → 45 lb.
- **Se convierte solo si el socio cambia el número.** Al revés sí se pierde: 40 kg se ven como 88,2 lb, y convertirlas daría 40,01 kg. Si guarda sin tocar, se envían los 40,00 originales.
- En el celular el peso se maneja como entero en centésimas de kilo, para comparar sin errores de decimales.
- La primera vez que el socio abre la pantalla de entrenamiento, la app le **pregunta si usa kg o lb** (decisión 9). No hay unidad por defecto y se puede cambiar después en la misma pantalla.
- La unidad elegida se guarda en el celular, por usuario. No necesita columna ni endpoint. Al cambiar de teléfono, o después de cerrar sesión (decisión 2), se vuelve a preguntar.

### 2.3 Si el entrenador cambia la rutina

| Caso | Qué pasa |
|---|---|
| Edita la rutina | Las series siguen, porque dependen del ejercicio y no del detalle. |
| Edita mientras el socio entrena | El socio termina con la versión que abrió. La nueva aparece en la siguiente sesión. |
| Quita un ejercicio que el socio ya anotó sin red | La serie se acepta al subir. No marca completado, porque ya no está en la rutina. |
| Asigna una rutina nueva con el mismo ejercicio | "La vez pasada" y el récord continúan. |
| Se borra la rutina (hoy no se puede desde la app ni la web) | La sesión queda con `rutina_id` nulo y conserva el nombre. |
| Llega una rutina inexistente o de otra persona | Se guarda sin rutina. No se pierde la serie ni se revela si esa rutina existe. |

### 2.4 Endpoints

Todos van en un controlador nuevo, `/api/entrenamientos`, solo para `ROLE_SOCIO`. El socio sale de la sesión con `SocioDeSesion`, como en `ComidaController`. Las respuestas llevan `Cache-Control: no-store`. Nada depende de SUPERADMIN, así que puede construirse en paralelo con el rediseño de roles.

#### `POST /api/entrenamientos/sincronizar`

Sirve para crear, corregir y borrar. Máximo 200 series por envío.

```json
{
  "socioId": "6f0c1c1e-0000-4000-8000-000000000001",
  "enviadoEn": "2026-12-22T02:41:07Z",
  "sesiones": [{
    "id": "b1a7c0de-0000-4000-8000-000000000010",
    "rutinaId": "c2b8d1ef-0000-4000-8000-000000000020",
    "iniciadaEn": "2026-12-22T01:58:00Z",
    "series": [
      { "id": "d3c9e2f0-0000-4000-8000-000000000031", "ejercicioId": 25, "numero": 1,
        "pesoKg": 40.00, "repeticiones": 10, "realizadaEn": "2026-12-22T01:58:00Z",
        "revision": 1, "eliminada": false },
      { "id": "d3c9e2f0-0000-4000-8000-000000000032", "ejercicioId": 25, "numero": 2,
        "pesoKg": 42.50, "repeticiones": 0, "realizadaEn": "2026-12-22T02:01:10Z",
        "revision": 1, "eliminada": false }
    ]
  }]
}
```

Respuesta `200`, con un resultado por serie:

```json
{
  "sesiones": [{ "id": "b1a7c0de-0000-4000-8000-000000000010", "fecha": "2026-12-21" }],
  "series": [
    { "id": "d3c9e2f0-0000-4000-8000-000000000031", "estado": "GUARDADA" },
    { "id": "d3c9e2f0-0000-4000-8000-000000000032", "estado": "RECHAZADA",
      "codigo": "VALIDACION", "mensaje": "Las repeticiones van de 1 a 500." }
  ]
}
```

| Estado | Significado | Qué hace la app |
|---|---|---|
| `GUARDADA` | Se creó, corrigió o borró. | La marca como subida. |
| `YA_ESTABA` | Es un reintento. | La marca como subida. |
| `DESACTUALIZADA` | El servidor tiene otra versión igual o más nueva. Viene en `serie`. | Reemplaza la suya y avisa. |
| `RECHAZADA` | Dato inválido. | La muestra con el motivo para corregirla. |

Una serie mala no frena a las demás: por eso los rechazos van por serie y no como error del envío completo.

`socioId` no decide de quién son los datos. Es una protección: si no coincide con la sesión, se rechaza todo. Evita que las series de una persona terminen en la cuenta de otra en un celular compartido.

#### `GET /api/entrenamientos/resumen`

Devuelve la última sesión y el récord de cada ejercicio que esté en alguna rutina del socio y tenga historial.

```json
{
  "ejercicios": [{
    "ejercicioId": 25,
    "ultimaSesion": {
      "id": "a0a6b9cd-0000-4000-8000-000000000009", "fecha": "2026-12-18",
      "series": [{ "id": "e4d0f301-0000-4000-8000-000000000041", "numero": 1,
                   "pesoKg": 40.00, "repeticiones": 10, "revision": 1 }]
    },
    "record": { "serieId": "e4d0f301-0000-4000-8000-000000000040",
                "pesoKg": 45.00, "repeticiones": 6, "fecha": "2026-12-04" }
  }]
}
```

#### `GET /api/entrenamientos/ejercicios/{ejercicioId}/series?antesDe=2026-12-01&limite=10`

Devuelve las últimas sesiones con ese ejercicio, con la misma forma de `ultimaSesion`. `limite` cuenta sesiones, 10 por defecto y 50 como máximo. Sirve para corregir un dato viejo.

#### Cambio en un endpoint existente

Cada ejercicio de `GET /api/operacion/socio/{socioId}/rutinas` agrega `equipo` y `pesoEsAsistencia`. Las versiones viejas de la app ignoran los campos que no conocen.

#### Errores del envío completo

| HTTP | Código | Cuándo | Qué hace la app |
|---|---|---|---|
| 400 | `SOLICITUD_INVALIDA` / `REGLA_NEGOCIO` | JSON roto o más de 200 series | Conserva todo, deja de insistir y avisa. |
| 401 | `NO_AUTENTICADO` | Sesión vencida | Conserva todo y espera el próximo inicio de sesión. |
| 403 | `ACCESO_DENEGADO` | No es socio | Conserva todo. |
| 403 | `SESION_DE_OTRO_SOCIO` (nuevo) | `socioId` no coincide | Conserva todo y no reintenta con esa cuenta. |
| 403 | `CAMBIO_PASSWORD_REQUERIDO` | Clave temporal | Conserva todo hasta que la cambie. |
| 404 | — | API anterior a esta función | Conserva todo y reintenta más tarde. |
| 409, 429, 5xx o sin red | — | Falla temporal | Reintenta, cada vez con más espera. |

La regla general: **una serie pendiente nunca se borra por un error**.

### 2.5 Reintentos, dos celulares, correcciones y borrados

- **Reintento.** El `id` se crea al mostrar la fila, no al tocar Guardar. Así un doble toque tampoco duplica. El servidor inserta o actualiza en una sola operación (`INSERT … ON CONFLICT (id) DO UPDATE`), y solo si la fila es del mismo socio y la revisión es mayor. Dos envíos simultáneos no duplican.
- **Corregir.** Se envía el mismo `id` con la revisión siguiente. Si la primera versión llega tarde, se ignora.
- **Borrar.** Es una corrección con `eliminada: true`. La fila queda, para que un reintento atrasado no la reviva. "Deshacer" sube otra revisión.
- **Dos celulares, series distintas.** Cada uno crea su sesión y se guardan las dos. "La vez pasada" muestra la más reciente. El completado no se duplica.
- **Dos celulares, la misma serie.** Gana la primera que llega. El segundo recibe `DESACTUALIZADA`, muestra el valor guardado y avisa "Esta serie se cambió en otro celular". Si quiere, la corrige de nuevo.
- **Un `id` que ya usa otra persona.** Se rechaza esa serie con `ID_NO_DISPONIBLE`, sin mostrar datos ajenos. La app genera otro.

Dos cuidados al construir. El SQL nativo no pasa por el filtro de `@TenantId`, así que debe llevar `gimnasio_id` y `socio_id` a mano. Y las series se procesan ordenadas por `id`, para que dos envíos no se bloqueen entre sí.

### 2.6 Qué fecha lleva una serie

- El celular manda instantes en UTC. El servidor guarda UTC y calcula el día con `FechaNegocio.zona()`.
- **El día es el de la sesión**, según su primera serie. En el ejemplo de arriba, las 01:58 UTC del 22 son las 7:58 p. m. del **21** en Managua.
- **Cruza la medianoche:** si empieza el lunes a las 11:40 p. m. y termina el martes, todo cuenta para el lunes.
- **Se sube al día siguiente o una semana después:** conserva el día en que se entrenó. El avance se suma a esa semana.
- **Reloj del celular mal puesto:** el servidor compara `enviadoEn` con su hora. Si difieren más de 15 minutos, corre los instantes esa diferencia. El margen cubre los 4 minutos que tarda la API en despertar. Después de corregir, nada queda en el futuro.
- La fecha se fija al crear la sesión; un reintento no la mueve.
- La zona horaria hoy es una sola para todo el servidor (`util/FechaNegocio.java:61-65`). Este plan no lo cambia.

**Cuándo empieza otra sesión.** La app sigue en la misma si es la misma rutina y pasaron menos de 4 horas desde la última serie. "Terminar" también la cierra. Una sesión se crea con la primera serie guardada, así no quedan vacías.

## 3. Convivencia con el "completado" actual

- **App vieja:** sigue igual. El endpoint de completar no cambia. Quien no actualiza no tendrá series, pero sí avance semanal.
- **App nueva, marca automática:** el servidor marca el ejercicio cuando una serie **nueva** completa las que pide la rutina, con la fecha de la sesión. La app lo pinta al momento. Si la rutina no dice cuántas series, basta una.
- **Nunca desmarca solo.** Borrar una serie no quita el completado, y un reintento no vuelve a marcar algo que el socio desmarcó. Para quitarlo está el check.
- **Check manual:** se mantiene para cardio y para quien hizo menos series. En la app nueva también se guarda primero en el celular; se sube después de las series, con su `fecha`, al endpoint de siempre.
- **Dos caminos a la vez:** ya existe una clave única por rutina, ejercicio y día. La marca automática usa `ON CONFLICT DO NOTHING`.
- **Racha:** sin cambios. Entrenar no suma racha; entrar al gimnasio, sí.
- **Datos históricos:** los completados viejos se quedan como están. No se inventan series a partir de ellos; la primera vez se muestra lo sugerido por la rutina.

**Arreglo previo (PR 1, hecho).** La migración `V23` hace que `ejercicios_completados` apunte a `rutinas` y a `ejercicios`, no a `detalle_rutinas`:

- Editar la rutina ya no borra nada, tampoco el historial de los ejercicios que el entrenador quita. Si vuelve a agregar uno, su historial reaparece.
- Un ejercicio quitado no sale en la rutina ni cuenta en el avance, que así no pasa de 100 %. Tampoco se puede marcar ni desmarcar.
- Borrar la rutina o el socio sigue borrando sus completados.

Lo que se borró antes de este arreglo no se recupera.

## 4. La app

### 4.1 Pantalla de entrenamiento

```
 ←  Press de banca con barra      2 de 6
    La vez pasada: 40 × 10
    Tu entrenador sugiere: 42,5 × 8

    1   40 kg × 10   ✓
    2   40 kg × 10   ← ahora
    3   40 kg × 8
    + Agregar serie

    Guardado en el celular · 2 por subir
 ─────────────────────────────────────────
    PESO    [  −  ]    40 kg    [  +  ]
    REPS    [  −  ]     10      [  +  ]

    [          GUARDAR SERIE           ]
```

- En los ejercicios con mancuernas (`equipo` = `Mancuerna`), la fila del peso dice **"Peso de una mancuerna"** (decisión 5).
- Los controles van en la mitad de abajo, al alcance del pulgar, y sirven igual con la derecha o la izquierda.
- Al guardar: vibra, marca la serie, pasa a la siguiente y arranca el descanso. Durante 5 segundos ofrece "Deshacer".
- Tocar una serie guardada permite corregirla o borrarla.
- "Agregar serie" suma una fila solo en esta sesión; no cambia la rutina.
- La demostración (GIF) sigue a un toque.
- Todas las rutinas usan esta pantalla. El socio puede hacer los ejercicios en el orden que quiera.

### 4.2 Qué valor sale precargado

Se usa el primero que exista:

1. Lo que el socio ya cambió en esa fila y no ha guardado.
2. La serie del mismo número de la última sesión con ese ejercicio, en cualquier rutina.
3. Si la vez pasada hubo menos series: la anterior de hoy o, si no hay, la última de aquella vez.
4. Lo sugerido por la rutina (peso y repeticiones).
5. Si la rutina no sugiere peso: 0 "Sin peso" en ejercicios de peso corporal; en los demás el peso queda vacío y hay que ponerlo.

Si la sugerencia del entrenador es distinta de la vez pasada, se muestra aparte, pero no cambia lo precargado. "La última sesión" es la más reciente entre lo que hay en el celular y lo que mandó el servidor, sin contar la actual.

### 4.3 Botones + y −

| | Un toque | Mantener | Tocar el número |
|---|---|---|---|
| Peso en kg | 2,5 kg | Repite más rápido | Teclado para el valor exacto |
| Peso en lb | 5 lb | Repite más rápido | Teclado para el valor exacto |
| Repeticiones | 1 | Repite más rápido | Teclado |

El toque lleva al siguiente múltiplo: 41 kg pasa a 42,5, y 88,2 lb pasa a 90. El peso no baja de 0 ni las repeticiones de 1. La unidad se pregunta la primera vez (sección 2.2) y se cambia en la misma pantalla.

### 4.4 Descanso

- Dura lo que diga la rutina; si no dice, 60 segundos, el valor inicial de la app del entrenador.
- Se puede saltar o mover 15 segundos en cada sentido.
- Se guarda la **hora de fin**, no una cuenta que baja. Al volver a la app, el tiempo es correcto.
- **Avisa solo con la app abierta** (decisión 8), con vibración y texto. La pantalla encendida (sección 4.5) hace que ese sea el caso normal.
- Con la app en segundo plano o la pantalla apagada no hay aviso. Al volver, se ve el tiempo que falta o que el descanso ya terminó.
- No hay servicio, alarma, notificación ni permiso nuevo.

### 4.5 Pantalla encendida

Solo en la pantalla de entrenamiento y con la app al frente. Se libera al salir, al terminar o tras 15 minutos sin tocar nada, para cuidar la batería. No requiere permisos.

### 4.6 Sin conexión y sincronización

- **Base local (Room):** rutinas del socio, sesiones, series, checks pendientes y el resumen. Todo separado por usuario y gimnasio. Al cerrar sesión o entrar otra cuenta se borra, menos lo pendiente de subir (sección 4.7). El PR 3 crea las rutinas y los checks; el PR 4 agrega el resto con una migración de Room.
- **Lectura:** la app muestra primero lo guardado y actualiza por detrás. Si hay rutina guardada, no espera a la API.
- **Subida (WorkManager):** se programa al guardar, espera unos segundos para juntar series y corre cuando hay red. Un solo trabajo a la vez. Si falla, reintenta con espera creciente, también con la app cerrada.
- **API dormida:** la subida corre fuera de la pantalla, así que los 4 minutos no se notan. Si se corta la espera, el reintento no duplica.
- **Estados visibles:** "Guardado en el celular · N por subir", "Subiendo…", "Todo subido" y "No se pudo subir · Reintentar". Una serie rechazada muestra su motivo.
- **Checks rechazados:** si la API no acepta un check, la app muestra el motivo con **Reintentar** y **Descartar** (este pide confirmación). También se intenta de nuevo al volver a entrar.
- **Día del check:** lo pone el reloj del celular. Si la hora o la zona están mal puestas, el check puede contar en otro día. Las series sí se corrigen (sección 2.6).
- **Limpieza:** las series ya subidas se borran del celular a los 30 días; los checks subidos, al actualizarse la rutina. Lo pendiente no se borra por antigüedad, por un error, al cerrar sesión ni al cambiar de cuenta.

### 4.7 Sesión, cierre y cambio de cuenta

Regla (decisión 2): sin conexión y con la sesión vencida se entrena **solo con los datos de ese socio que ya están en el celular**. Esos datos se borran al **cerrar sesión** o al **entrar otra cuenta**, menos lo pendiente de subir, que queda oculto hasta que vuelva su dueño (decisión 7). Que la sesión venza no es cerrarla: no borra nada.

| Caso | Comportamiento |
|---|---|
| La sesión vence mientras entrena | No sale de la pantalla. Aviso: "Tu sesión venció. Tus series quedan en este celular; inicia sesión al terminar." |
| Abre la app con la sesión vencida | Botón "Entrenar sin conexión" en el login, solo con lo guardado de la última cuenta. Sin datos guardados no hay botón. |
| Cierra sesión sin nada pendiente | Se borran sus datos del celular: rutina, sesiones, series, resumen y unidad elegida. El botón "Entrenar sin conexión" desaparece. |
| Cierra sesión con series o checks pendientes | Aviso "Tienes 6 series sin subir", con **Subir y cerrar**, **Cerrar igual** y **Cancelar**. Con "Cerrar igual" se borra todo menos lo pendiente, que queda oculto, y se sube cuando vuelve su dueño. Mientras no exista el PR 4, el diálogo de cerrar sesión solo avisa cuántos checks quedan sin subir. |
| Entra otra cuenta | Los datos de la anterior se borran antes de mostrar nada; la nueva no los ve ni los sube. Lo pendiente de la anterior queda oculto y se sube cuando vuelva a entrar. |
| Vuelve el dueño de lo pendiente | Lo suyo reaparece y se sube solo. |
| Desinstala la app con pendientes | Se pierden. El aviso de "por subir" es la protección. |

Hoy, al abrir con el token vencido la app borra todo, incluido el id del usuario (sección 1.4). Para cumplir la regla hay que conservar ese id y distinguir un vencimiento de un cierre de sesión.

### 4.8 Accesibilidad

- Botones + y − de 64 dp o más; ninguno por debajo de 48 dp.
- TalkBack lee la acción y el valor: "Subir peso, 40 kilos". Tras guardar: "Serie 2 guardada, 40 kilos por 10".
- El descanso se anuncia al empezar y al terminar, no cada segundo.
- Ningún estado depende solo del color. Funciona con letra al 200 % y en modo claro y oscuro.

### 4.9 Cardio y ejercicios por tiempo

Decidido (decisión 1):

- **Fuerza y Funcional:** se anotan series con peso y repeticiones.
- **Cardio, Movilidad y Estiramiento:** muestran duración, distancia y demás datos, y se marcan con el check.

Una plancha asignada como Fuerza o Funcional se anotaría en repeticiones, que no es lo ideal. Conviene asignarla como Movilidad hasta que se pueda registrar tiempo. Agregarlo después son columnas nuevas, sin rehacer lo anterior.

## 5. Récord personal por ejercicio

**Definición:** la serie con más peso; si hay varias con ese peso, la de más repeticiones.

| Caso | Resultado |
|---|---|
| 45 × 6 después de 40 × 10 | Récord: pesa más. |
| 45 × 8 después de 45 × 6 | Récord: mismo peso, más repeticiones. |
| 45 × 6 otra vez | No es récord nuevo. Conserva la fecha de la primera vez. |
| 40 × 15 con récord 45 × 6 | No es récord. |
| Peso corporal (0 kg) | Cuentan las repeticiones, con la misma regla. |
| Primera vez con el ejercicio | Queda como récord, pero sin felicitación. |
| Corrige o borra la serie del récord | Se recalcula y vuelve la siguiente mejor. |
| Máquinas asistidas | Sin récord en esta versión. |

- **Dónde se calcula:** en el servidor, al consultar, con las series no borradas. No se guarda en una tabla; así una corrección nunca deja un récord falso.
- **En el celular:** compara cada serie con el récord conocido y con lo pendiente, para felicitar al instante. Si el servidor dice otra cosa, manda el servidor.
- **Qué ve el socio:** "Tu récord: 45 kg × 6 · 4 dic 2026" en cada ejercicio, y "¡Nuevo récord!" al superarlo. Al tocarlo abre las últimas sesiones de ese ejercicio, donde puede corregir o borrar.

El récord cuenta series de todas las rutinas del socio dentro de su gimnasio.

## 6. Fase 2: gráficas y vista del entrenador

No se construye ahora. Queda abierta porque:

- Cada serie guarda peso, repeticiones, ejercicio y fecha: alcanza para gráficas de peso y volumen.
- Las sesiones guardan la rutina, para comparar lo planeado con lo hecho.
- El entrenador entraría por endpoints aparte, de solo lectura, limitados a su sucursal con `@accesoSocio.entrenadorDeSucursal`, que ya existe (`security/AccesoSocio.java:31-40`).

Antes de abrirle los datos al entrenador hay que avisarle al socio en la app.

## 7. Pruebas

### API, unitarias

- Validación: peso −1, 0, 1000 y 1000,01; repeticiones 0, 1, 500 y 501; número 0 y 51.
- Redondeo: 20,411657 se guarda como 20,41.
- Fecha: 01:58 UTC del 22 da el 21; la sesión que cruza medianoche queda en un solo día; una subida tardía conserva el día.
- Reloj: 4 minutos de diferencia no se corrigen; un día de diferencia, sí.
- Récord: cada fila de la tabla de la sección 5.
- Avance semanal: un completado de un ejercicio que ya no está en la rutina no cuenta y nunca pasa de 100 %. (Cubierto en el PR 1.)

### API, integración con PostgreSQL real

- **Editar la rutina conserva los completados.** Hecha en el PR 1 (`CompletadosAlEditarRutinaIntegrationTest`): fallaba antes del arreglo y pasa después.
- El mismo envío dos veces, y dos envíos iguales a la vez: una sola fila.
- La revisión 2 llega antes que la 1: queda la 2.
- Borrar y luego recibir la creación atrasada: sigue borrada.
- Dos celulares corrigen la misma serie: el segundo recibe `DESACTUALIZADA` con el valor guardado.
- Una serie mala entre nueve buenas: se guardan nueve.
- Editar la rutina con historial: siguen las series, la última vez y el récord.
- Marca automática al llegar a las series planeadas; un reintento no vuelve a marcar.
- **Entre socios:** B no lee, corrige ni borra series de A, aunque conozca el `id`. Con `socioId` ajeno responde 403.
- **Entre gimnasios:** lo mismo con un socio de otro gimnasio, incluido el `id` repetido y el SQL nativo.
- Autorización: sin sesión, 401; administrador, recepcionista y entrenador, 403.

### App, unitarias

- Libras ida y vuelta en todo el rango; guardar sin tocar conserva los 40,00 kg.
- Pasos: 41 → 42,5; 88,2 lb → 90; tope inferior.
- Orden de precarga: un caso por cada nivel de la sección 4.2.
- Doble toque en Guardar: una sola serie.
- Cerrar sesión o entrar otra cuenta borra los datos del socio anterior, pero conserva sus pendientes ocultos; una sesión vencida no borra nada.
- Los pendientes de A no se ven ni se envían con la sesión de B, y se envían cuando vuelve A.
- La unidad se pregunta la primera vez y no se vuelve a preguntar mientras siga la sesión.
- Un ejercicio con mancuernas muestra "Peso de una mancuerna".
- Cada respuesta de la sección 2.4: ninguna borra pendientes.
- El descanso es correcto al volver después de un rato.

### App, en dispositivo

La CI solo corre las pruebas unitarias de Android y compila. Esto se prueba a mano, o en emulador:

- Modo avión: entrenar completo, cerrar la app, reabrir y conectar. Todo sube una vez.
- API dormida: entrenar sin esperas visibles.
- Descanso: salir de la app y volver muestra el tiempo correcto.
- Subida de lo pendiente con la app cerrada, en al menos dos marcas de teléfono y con ahorro de batería.
- TalkBack y letra al 200 %.
- Actualizar desde la versión actual sin perder la sesión ni la marca del gimnasio.

## 8. Partición en PR

| PR | Contenido | Depende de | ¿Se despliega solo? |
|---|---|---|---|
| 1. `fix/completados-al-editar-rutina` (**hecho**) | Migración `V23`, avance contado sobre la rutina vigente y pruebas. | — | Sí. Útil aunque no se haga lo demás. |
| 2. `feat/api-registro-series` (en construcción) | Migración `V25` de las tablas y la columna, los tres endpoints, marca automática, récord y campos nuevos de la rutina. | 1. No se mergea antes que el PR 2 de roles, que trae la `V24` | Sí. Nadie lo usa hasta que salga la app. |
| 3. `feat/app-base-local` (en construcción) | Room, WorkManager, clase `Application`, rutina guardada en el celular, checks que no se pierden y borrado de los datos al cerrar sesión o entrar otra cuenta. | — | Sí. Mejora visible: rutina sin conexión. |
| 4. `feat/app-entrenar` | Pantalla de entrenamiento, precarga, pregunta de kg o lb, descanso con la app abierta, pantalla encendida, subida, avisos de sesión y cierre con pendientes. | 2 desplegado y 3 | Sí. |
| 5. `feat/app-record-historial` | Récord, felicitación, últimas sesiones y corrección de datos viejos. | 4 | Sí. |

- **Cuándo:** los PR 2 y 3 se construyen en paralelo, sin esperar al rediseño de roles. El PR 3 no usa nada de la API nueva.
- **Fuera de alcance:** el aviso del descanso en segundo plano, que era un PR aparte (decisión 8).
- **Orden de despliegue:** la API del PR 2 debe estar en producción antes de repartir la app del PR 4. Si se invierte, las series esperan en el celular; no se pierden.
- La regla de cierre de la opción B empieza en el PR 3 con los checks. El PR 4 la extiende a las series y agrega "Subir y cerrar"; eso no se separa del PR 4, porque sin eso se podrían perder o confundir datos.
- "Entrenar sin conexión" con la sesión vencida va en el PR 4.
- Hay dos migraciones, una por PR, según `docs/MIGRACIONES.md`. El PR 1 usó `V23` y el PR 2 usa `V25`. La `V24` es del rediseño de roles, así que ese PR se mergea antes.
- La app era siempre versión 1. El PR 3 la sube a `versionCode` 2 (`1.1`), y cada entrega con cambios en la app lo sube otra vez para poder distinguirlas.
- **Room y KSP: comprobado el 21-dic-2026.** Room 2.8.5, KSP 2.3.12 y WorkManager 2.12.0 funcionan con AGP 9.1.0 y Kotlin 2.2.10, sin cambiar las versiones del proyecto.

## 9. Riesgos y decisiones

### Riesgos

| Riesgo | Cómo se cubre |
|---|---|
| Algunas marcas cierran apps en segundo plano | El dato no se pierde: queda en el celular y sube al volver a la app. |
| Perder o desinstalar el celular con pendientes | Se sube tan pronto hay red y el pendiente siempre se ve. |
| Un dedazo crea un récord falso (400 en vez de 40) | "Deshacer" y corrección en el historial. |
| El rediseño de roles cambia lo que este plan usa | El PR 2 no toca la seguridad y se mergea después del PR de roles. Antes de mergear se revisan `ROLE_SOCIO`, `SocioDeSesion` y `RutinaResponseMapper` contra lo que deje ese rediseño. |

### Series sin subir al cerrar sesión o cambiar de cuenta: opción B

Una serie (o un check) sin subir es un dato del socio que **solo existe en ese celular**: si se borra, se pierde. Por eso la decisión 2 (borrar al cerrar sesión o entrar otra cuenta) necesitaba una excepción. Gabo eligió la **B**:

| Opción | Qué pasa | Costo |
|---|---|---|
| A. Borrar todo, con aviso (descartada) | "Cerrar igual" y el cambio de cuenta borran también lo pendiente. | Se pierden series reales. |
| **B. Borrar todo menos lo pendiente (elegida)** | Se borran rutina, resumen y series ya subidas. Lo pendiente queda oculto, no sirve para entrenar sin conexión y se sube cuando vuelve su dueño. | Quedan datos de ese socio en el celular después de cerrar sesión. |
| C. No dejar cerrar sesión con pendientes (descartada) | Solo "Subir y cerrar". | Sin internet no se puede cerrar sesión. |

### Decisiones tomadas y lo que se descartó

1. **Cardio, movilidad y estiramiento, solo con check.** Descartado: anotar minutos y distancia desde ya (otra pantalla, otras columnas y otra definición de récord).

2. **Entrenar sin conexión con la sesión vencida: sí, con los datos ya guardados de ese socio.** Sin esto, quien abre la app en el gimnasio al día siguiente espera a que despierte la API o no entrena con ella. El costo: quien tenga el celular desbloqueado puede ver la rutina y los pesos, y nada más. No se alarga la sesión para resolverlo, porque afecta la seguridad de toda la cuenta.

3. **El ejercicio se completa solo al terminar las series planeadas.** El check manual se conserva. Descartado: dejarlo siempre manual, con un toque más por ejercicio.

4. **Récord: mayor peso, con desempate por repeticiones. Las máquinas asistidas, sin récord.** Descartado: estimar el máximo a una repetición; premia series largas, pero muestra un peso que el socio nunca levantó.

5. **En mancuernas se anota el peso de una**, el número que trae impreso, y la app lo dice en pantalla. Cambiarlo después mezclaría datos.

6. **El arreglo de los completados se hizo primero** (PR 1). Los PR 2 y 3 van en paralelo con el rediseño de roles.

7. **Al cerrar sesión o entrar otra cuenta, lo pendiente se conserva oculto** (opción B, arriba).

8. **El descanso avisa solo con la app abierta.** Descartado: un servicio corto con alarma y notificación. Era la parte con más dudas técnicas, pedía un permiso y dependía de la marca del teléfono.

9. **Kg o lb se pregunta la primera vez.** Descartado: empezar en kilos; quien entrena en libras podría anotar 100 lb como 100 kg sin notarlo.

## Fuentes sobre Android

- [Versiones de Room](https://developer.android.com/jetpack/androidx/releases/room) y [de WorkManager](https://developer.android.com/jetpack/androidx/releases/work): ambas admiten el mínimo actual de la app, Android 7.
- [KSP y Kotlin integrado en AGP 9](https://developer.android.com/build/migrate-to-built-in-kotlin)
