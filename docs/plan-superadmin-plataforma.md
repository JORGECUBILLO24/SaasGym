# Plan: separar el superadmin de plataforma del administrador del gimnasio

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** el superadmin administra gimnasios desde `/plataforma` y no puede ver ni tocar los datos de ninguno; el administrador manda en su gimnasio, incluida la marca.

**Architecture:** la plataforma es una fila reservada de `gimnasios` marcada con `es_plataforma`, donde viven solo cuentas SUPERADMIN. Toda petición de un superadmin fuera de `/api/plataforma/**` se rechaza en `SecurityConfig` (cerrado por defecto) y el acceso raíz que apagaba el filtro por gimnasio desaparece. Las cifras de varios gimnasios salen de una única consulta SQL agregada.

**Tech Stack:** Spring Boot 4.0.x, Spring Security 7, Hibernate `@TenantId`, PostgreSQL, Flyway, React/Vite, Vitest.

**Spec:** la sección 2 de este documento (modelo decidido por Gabo).

**Estado:** aprobado por Gabo el 21-dic-2026, con los ajustes de la sección 1. Punto de partida: `main` en b93eaab3 (PR #60). Lo construye una sola sesión, con una revisión independiente al final de cada PR.

---

## 1. Decisiones tomadas

La cuenta superadmin actual **no se mueve**. Se queda en Spartan Gym y pasa a ser su ADMIN, con el mismo correo, la misma contraseña y todo su historial. Aparte se crea una cuenta nueva de plataforma. Así ninguna rutina, venta o cambio registrado queda apuntando a alguien que Hibernate ya no encuentra.

| # | Decisión |
|---|---|
| 1 | La cuenta actual queda como ADMIN de Spartan Gym y se crea otra para la plataforma (sección 5) |
| 2 | El correo de la cuenta de plataforma sale de la variable `PLATAFORMA_ADMIN_EMAIL`, nunca de una migración ni del repo. Si falta, la API arranca igual y avisa en el log. Mientras esa cuenta no exista, la actual no se degrada. Ni el correo ni el hash se escriben en el log |
| 3 | Registrar un gimnasio ya no pide contraseña: devuelve un enlace de un solo uso que dura 24 horas |
| 4 | El nombre y correo de los administradores se ven solo en «Restaurar acceso». Queda registrado quién generó cada enlace, cuándo y para quién, sin guardar el enlace |
| 5 | Si el dueño cambia el nombre del gimnasio por uno que ya usa otro, se rechaza (409) |
| 6 | Restaurar un acceso cierra las sesiones de ese administrador. Suspender un gimnasio cierra las de todas sus cuentas, y no reviven al reactivarlo |
| 7 | Los PR 3 y 4 llegan juntos a producción: el fork no se sincroniza hasta tener los dos |

**Qué cambió frente a la propuesta.** La cuenta la creaba una segunda migración. Flyway no sirve para esto: corre una sola vez, así que si la variable faltara ese día la cuenta no se crearía nunca. Pasa a hacerlo la API al arrancar, y lo reintenta en cada arranque hasta lograrlo. Queda una sola migración.

## 2. Modelo decidido (especificación)

**Superadmin de plataforma**
- No pertenece a ningún gimnasio real: no sale en Personal, ni al elegir entrenador, ni en ninguna lista. Su login no pide el slug de un gimnasio cliente.
- No usa ningún endpoint de operación de un gimnasio: 403. El acceso raíz sale de `JwtAuthenticationFilter`.
- Lo que lee varios gimnasios vive solo en `/api/plataforma/**` y solo con cifras agregadas.
- Acciones: (a) registrar un gimnasio con su primer admin; (b) suspender y reactivar: suspendido = nadie entra y las sesiones abiertas dejan de funcionar; (c) restaurar el acceso del admin con un enlace de un solo uso para enviar por WhatsApp, sin ver ni poner contraseñas, y con registro de quién lo generó; (d) métricas por gimnasio: nombre, slug, estado, fecha de alta, sucursales, socios registrados, socios con acceso hoy y última actividad (último pago o asistencia), sin datos personales.

**Administrador del gimnasio (dueño)**
- Todo su gimnasio y sucursales, incluidos nombre comercial, logo, colores y moneda.
- Crea otros administradores de SU gimnasio, no superadmins.
- El último administrador activo no se puede desactivar ni degradar.

**Recepción, entrenador y socio:** sin cambios.

**Web:** panel `/plataforma` propio, con su layout. `/admin` queda sin nada de plataforma. Un superadmin que entra a `/admin` va a `/plataforma`.

## Global Constraints

- Ninguna contraseña ni clave en migraciones, código, logs o descripciones de PR. El enlace de acceso tampoco se escribe en el log.
- Postgres sigue en Neon. Sin correo en producción: nada de esto puede depender de que llegue uno.
- Migraciones: V23 la usa el arreglo de los ejercicios completados (PR #62). Roles toma V24, que aquí se llama **VA**. El PR #62 tiene que llegar a producción antes que el PR 2 o junto con él: Flyway no aplica V23 si V24 ya corrió, y la API no arrancaría.
- El correo de `PLATAFORMA_ADMIN_EMAIL` y los hashes no se escriben en el log. Cuidado con los errores de PostgreSQL: el mensaje de clave duplicada incluye el correo, así que se registra solo la clase de la excepción.
- Un PR por bloque: push y PR al terminar con pruebas en verde; nunca merge, nunca push a main, sin `Co-Authored-By`.
- API: `SAASGYM_IT_DB_URL=… ./mvnw -q clean test`. Web: `npm run -s lint && npx tsc --noEmit && npx vitest run && npm run -s build`.

## Review Focus

1. Dos administradores se desactivan entre sí a la vez: debe quedar uno activo. (Tarea 2)
2. Se genera un segundo enlace de acceso: el primero deja de servir. (Tarea 5)
3. Se pide un enlace para un gimnasio suspendido: 409 que diga que primero hay que reactivarlo, no un enlace que no funciona. (Tarea 5)
4. `APP_WEB_RESET_PASSWORD_URL` falta o no es https fuera de local: error claro, no un enlace a `localhost` enviado por WhatsApp. (Tarea 5)
5. `PLATAFORMA_ADMIN_EMAIL` está mal escrita o ya la usa otra cuenta: la API arranca, no degrada a nadie y el aviso no muestra el correo. (Tarea 6)

---

## 3. Inventario de permisos de hoy

### API

`SUPERADMIN` aparece en 84 `@PreAuthorize` de 22 controladores: 82 son de operación del gimnasio y 2 de `GimnasioController`.

| Controlador | Anotaciones | Controlador | Anotaciones |
|---|---|---|---|
| Asistencia | 6 | Operacion | 9 |
| Catalogo | 2 | Pago | 5 |
| Configuracion | 1 | Personal | 6 |
| ControlBiometrico | 2 | Racha | 4 |
| CuentaBancaria | 3 | Reporte | 3 |
| Dashboard | 1 | Rutina | 5 |
| Finanza | 2 | Socio | 5 |
| Horario | 3 | Sucursal | 4 |
| Inventario | 6 | UsuarioPassword | 3 |
| Membresia | 4 | VentaProducto | 6 |
| Notificacion | 2 | **Gimnasio** (pasa a plataforma) | 2 |

**Quitar la palabra de las anotaciones no alcanza.** El superadmin también entra a endpoints que no nombran su rol, porque solo piden sesión: `GET` de grupos musculares, ejercicios y búsqueda; cuentas bancarias; horario; catálogo de inventario; tipos de membresía; sucursales; `operacion/me`, `me/foto` y notificaciones. Por eso la regla principal va en `SecurityConfig` y cubre también los endpoints futuros.

Otras decisiones por rol dentro del código: `JwtAuthenticationFilter:73` (acceso raíz), `ConfiguracionController:46` (marca), `CuentaBancariaController:29`, `InventarioController:69`, `DesbloqueoCuentaService:40-41`, `PasswordResetService:225-228`, `PersonalService:203`.

### Qué cambia para cada rol

| | Superadmin | Admin | Recepción, entrenador, socio |
|---|---|---|---|
| Endpoints de operación | Todos → 403 | Igual | Igual |
| `/api/plataforma/**` | Nuevo, solo este rol | 403 | 403 |
| Nombre, logo y colores | Los pierde | Los gana | Igual |
| Moneda | La pierde | Ya la tenía: la API no la restringe y la web la muestra | Igual |
| Crear administradores | La pierde | Ya podía por API y web | Igual |
| Quitar al último admin | — | Hoy se puede; pasa a 409 | — |

### Pantallas web

- `App.jsx`: `/admin`, `/recepcion` y `/pantalla-asistencia` admiten SUPERADMIN; `/admin/gimnasios` es solo suya.
- `AdminLayout.jsx:160`: entrada «Gimnasios». `Configuracion.jsx:100`: marca reservada.
- `Rutinas.jsx:156` y `:182`: lo ofrece como entrenador. `Usuarios.jsx`: aparece porque `listarPersonal` devuelve a todos.
- `Login.jsx` y `CambiarContrasena.jsx`: lo mandan a `/admin`.
- App Android: sin cambios. `LoginViewModel` ya rechaza todo lo que no sea socio o entrenador.

## 4. Diseño de la plataforma

**Fila reservada.** `gimnasios` gana `es_plataforma BOOLEAN NOT NULL DEFAULT FALSE`, con un índice único parcial que admite una sola fila `TRUE`. Su id es fijo (`Gimnasio.PLATAFORMA_ID`), para reconocerla sin consultar la base. Su slug es `_plataforma`: el registro solo acepta `[a-z0-9-]`, así que ningún cliente puede tenerlo ni chocar con él.

Se prefiere a dejar `gimnasio_id` vacío porque esa columna es obligatoria en `usuarios`, el token exige un gimnasio (`JwtService`) y Hibernate lo usa para filtrar. Con la fila reservada, el filtro normal hace el trabajo: el superadmin solo ve su propia fila vacía.

`TenantLookupService` la excluye de `buscarGimnasioActivoPorSlug` y de `listarGimnasiosActivos` (procesos nocturnos). Las métricas y la suspensión también la excluyen.

**Login propio.** `POST /api/auth/plataforma/login` con correo y contraseña. `TenantContextFilter` fija la plataforma para esa ruta sin leer ningún slug. Comparte con el login normal los límites de intentos y la cookie. Cambiar la contraseña usa el `/api/auth/cambiar-password` de siempre.

**Suspender.** Basta con `gimnasios.activo = false`. El filtro ya lo comprueba en cada petición: el login responde 404 `GIMNASIO_NO_ENCONTRADO`, las sesiones abiertas 401 `GIMNASIO_NO_DISPONIBLE`, y los procesos nocturnos lo saltan. Además, suspender sube `auth_version` a todas sus cuentas: al reactivarlo, cada quien vuelve a iniciar sesión.

**Restaurar acceso.** Al generar el enlace se sube `auth_version` del administrador, así que sus sesiones abiertas dejan de servir en ese momento. La contraseña anterior deja de valer cuando se usa el enlace. Cada enlace deja una fila en `enlaces_acceso_generados`: quién lo generó, para quién, de qué gimnasio, cuándo y cuándo vence. No se guarda el enlace ni nada con lo que se pueda reconstruir.

**Contratos nuevos**, todos solo para SUPERADMIN:

| Método y ruta | Entrada | Respuesta |
|---|---|---|
| `GET /api/plataforma/gimnasios` | — | 200, lista de `GimnasioPlataformaResponse` |
| `POST /api/plataforma/gimnasios` | `RegistroGimnasioRequest` sin `password` | 201 `RegistroGimnasioResponse` + `enlaceAcceso`, `enlaceVence` |
| `PATCH /api/plataforma/gimnasios/{id}/estado` | `{"activo": false}` | 200 `{"id", "activo"}` · 404 |
| `GET /api/plataforma/gimnasios/{id}/administradores` | — | 200, lista de `{id, nombre, correo}` activos · 404 |
| `POST /api/plataforma/gimnasios/{id}/administradores/{usuarioId}/enlace-acceso` | — | 200 `{enlace, vence}` · 404 · 409 si está suspendido |

## 5. La cuenta actual y sus referencias

Datos de Spartan Gym que pueden apuntar a la cuenta superadmin de hoy:

| Referencia | Qué es | Si la cuenta cambiara de gimnasio |
|---|---|---|
| `rutinas.entrenador_id` (obligatoria, a `personal`) | Rutinas que asignó | Fallaría al listar rutinas: se lee el nombre del entrenador y Hibernate ya no lo encuentra |
| `ventas_productos.vendedor_id` | Ventas que cobró | Fallaría o quedaría sin vendedor |
| `socio_cambios.actor_id` | Ediciones de socios | Apunta a alguien de otro gimnasio |
| `notificaciones`, `notificacion_lecturas`, `password_reset_tokens`, `codigos_verificacion_correo` | Avisos y enlaces suyos | Quedan con otro `gimnasio_id` que su dueño |
| `personal.usuario_id` | Su ficha | Sigue saliendo en Personal, sin usuario |
| `movimientos_financieros.usuario`, `ajustes_stock.usuario`, `validado_por`, `revisado_por`, `actor_email` | Solo texto | No se rompe |

| Opción | Referencias | Acceso de Gabo al gimnasio | Riesgo |
|---|---|---|---|
| Mover la cuenta y crear un ADMIN que herede | Reescribir hasta 8 tablas | Cuenta nueva sin contraseña: depende de que el panel genere bien el enlace | Alto. Si algo falla, Spartan Gym queda sin administrador |
| **Dejarla como ADMIN y crear la de plataforma** | Ninguna cambia | El mismo correo y contraseña de siempre | Bajo. Lo único que puede fallar es la cuenta nueva, que no opera nada |

**Creación al arrancar** (`CuentaPlataformaInicial`), en una sola transacción y con la fila de la plataforma bloqueada, por si arrancan dos instancias a la vez:

| Situación | Qué hace |
|---|---|
| Ya hay cuenta de plataforma (SUPERADMIN y activa) | No mira la variable. Si queda algún SUPERADMIN dentro de un gimnasio, lo pasa a ADMIN |
| No hay, y falta la variable | Avisa en el log y no cambia nada |
| No hay, la variable es válida y hay **un** superadmin activo en un gimnasio | Crea la cuenta con ese correo y una **copia del hash** de su contraseña, con `debe_cambiar_password = TRUE`. Después pasa los superadmins de gimnasio a ADMIN, les crea ficha en `personal` si no tienen y cierra sus sesiones |
| Hay **varios** superadmins activos | Avisa y no cambia nada: no adivina de quién copiar la contraseña |
| No hay **ninguno** (base nueva) | Avisa y remite a `docs/DEVELOPMENT.md`, que explica cómo crear el primero copiando el hash de una cuenta existente. Ese SQL también sirve si Gabo olvida la contraseña de la plataforma |
| Hay cuenta de plataforma, pero inactiva | No degrada a nadie y avisa: podría ser el último superadmin que funciona |
| El correo es inválido o ya lo usa otra cuenta | Avisa sin mostrarlo y no cambia nada |
| Cualquier error de base | Se deshace todo, avisa y la API arranca igual |

**Mientras la cuenta de plataforma no exista,** la actual conserva su rol en la base, pero trabaja como ADMIN de su propio gimnasio: entra a `/admin` y opera todo lo de Spartan Gym. Lo que no tiene hasta entonces es el panel de plataforma. Se hace así porque el acceso raíz y el rol de superadmin dentro de un gimnasio desaparecen con el PR 3; sin esta regla, la cuenta recibiría 403 en todo. La regla vive en un solo método, `Usuario.nombreRol()`: un SUPERADMIN fuera de la plataforma cuenta como ADMIN de su gimnasio.

**Esa cuenta sigue protegida.** `nombreRol()` decide solo lo que puede hacer quien actúa. Para saber si alguien puede tocar una cuenta se mira su rol real en la base: ningún otro administrador puede cambiarle la contraseña, el rol, la sucursal ni desactivarla. Si pudiera, le pondría una contraseña conocida y el siguiente arranque la copiaría a la cuenta de plataforma.

---

## 6. Los PR

| PR | Rama | Contenido | Efecto al desplegarlo |
|---|---|---|---|
| 1 | `feat/admin-dueno` | Marca para el admin y último admin protegido (API y web) | Los dueños ya editan su marca |
| 2 | `feat/plataforma-api` | VA, login y `/api/plataforma/**` | Nada visible: solo agrega |
| 3 | `feat/superadmin-fuera-del-gimnasio` | Cuenta creada al arrancar, 403 general, sin acceso raíz, sin `/api/gimnasios` | La cuenta actual pasa a ADMIN. **No sincronizar el fork todavía** |
| 4 | `feat/plataforma-web` | Panel `/plataforma` y limpieza de `/admin` | El registro de gimnasios pasa a su panel. **Sincronizar el fork ahora** |

Van en ese orden. Entre el 3 y el 4 no hay pantalla para registrar gimnasios: por eso los dos llegan juntos a producción, sincronizando el fork una sola vez. Los PR 3 y 4 lo recuerdan en su descripción. Spartan Gym opera normal en todo momento. Este plan viaja en el PR 1. El PR 1 toca `PersonalService`, igual que `fix/secretos-arranque`: se parte de main con esa rama ya mergeada o se resuelve el cruce.

### PR 1

### Task 1: el administrador edita la marca de su gimnasio

**Files:**
- Modify: `SpartanGymAPI/…/controllers/ConfiguracionController.java`, `services/ConfiguracionAppService.java`, `repositories/GimnasioRepository.java`
- Modify: `SpartanGymWeb/src/pages/Admin/sub_pages/Configuracion.jsx`
- Test: `integracion/ConfiguracionGuardarIntegracionTest.java`, `Configuracion.test.jsx`

**Interfaces:**
- Produces: `boolean GimnasioRepository.existsByNombreComercialIgnoreCaseAndIdNot(String nombre, UUID id)`

- [ ] **Step 1: pruebas que fallan.** En la API, con token de ADMIN:
  - `adminGuardaNombreLogoColoresYMoneda`: `PUT /api/configuracion` responde 200, y el `GET` devuelve los valores nuevos de `gymName`, `logoPrincipal`, `accentColor` y `currency`.
  - `cambiarElNombreActualizaElGimnasio`: `gimnasios.nombre_comercial` queda igual a `gymName`, sin espacios sobrantes.
  - `nombreDeOtroGimnasio_responde409YNoGuardaNada`: configuración y `nombre_comercial` intactos.
  - `recepcionNoEditaLaConfiguracion`: 403.
  - En la web, `el administrador edita nombre, logos y colores`: con `ROLE_ADMIN` existe el campo «Nombre del Gimnasio» y no existe el texto «Marca reservada al superadmin».
- [ ] **Step 2:** correrlas y verlas fallar.
- [ ] **Step 3: implementar.** Quitar `CONFIGURACION_DE_MARCA` y su filtro del controlador. `ConfiguracionAppService.guardar` actualiza `nombre_comercial` en la misma transacción cuando llega un `gymName` no vacío. Mensaje del 409: «Ya hay otro gimnasio registrado con ese nombre.» Quitar `esSuperAdmin` de `Configuracion.jsx`.
- [ ] **Step 4:** correrlas y verlas pasar.
- [ ] **Step 5:** commit `feat: el administrador edita la marca de su gimnasio`.

### Task 2: el último administrador activo no se puede quitar

**Files:**
- Modify: `services/PersonalService.java`, `repositories/UsuarioRepository.java`, `repositories/GimnasioRepository.java`
- Test: `integracion/UltimoAdministradorIntegracionTest.java`

**Interfaces:**
- Produces: `Optional<Gimnasio> GimnasioRepository.bloquearPorId(UUID id)` (`PESSIMISTIC_WRITE`); `long UsuarioRepository.countByGimnasioIdAndRol_NombreAndActivoTrueAndIdNot(UUID gimnasioId, String rol, UUID id)`

- [ ] **Step 1: pruebas que fallan**, en un gimnasio propio de la prueba:
  - `desactivarAlUltimoAdmin_responde409`: el usuario sigue activo.
  - `degradarAlUltimoAdmin_responde409`: conserva `ROLE_ADMIN`.
  - `conOtroAdminActivo_sePuede`: 200 en ambos casos.
  - `otroAdminInactivoNoCuenta`: 409.
  - `adminDeOtroGimnasioNoCuenta`: 409.
  - `dosAdminsSeDesactivanALaVez_quedaUno`: dos hilos con `CountDownLatch`; un 200, un 409 y un administrador activo.
  - `adminCreaOtroAdmin`: 201 o 200 según el contrato actual, y la cuenta queda en su gimnasio. `adminNoCreaSuperadmin`: rechazado.
- [ ] **Step 2:** correrlas y verlas fallar (las dos últimas ya pasan: fijan lo que existe).
- [ ] **Step 3: implementar** `private void protegerUltimoAdministrador(Usuario usuario)`. Si es un ADMIN activo, bloquea la fila del gimnasio, cuenta a los demás y lanza `ConflictoException`: «Es el único administrador activo del gimnasio. Nombra a otro antes de quitarlo.» Se llama en `actualizarRol` (solo si el rol nuevo no es ADMIN) y en `desactivarPersonal`.
- [ ] **Step 4:** correrlas y verlas pasar; luego la suite completa de API y web.
- [ ] **Step 5:** commit, push y PR.

### PR 2

### Task 3: fila de plataforma y login propio

**Files:**
- Create: `db/migration/VA__gimnasio_plataforma.sql`
- Modify: `models/Gimnasio.java` (`Boolean esPlataforma = false`), `services/TenantLookupService.java`, `security/TenantContextFilter.java`, `security/TenantContext.java`, `controllers/AuthController.java`
- Test: `integracion/LoginPlataformaIntegracionTest.java`; helper en `IntegracionPostgresBase`

**Interfaces:**
- Produces: `static final UUID Gimnasio.PLATAFORMA_ID`; `static <T> T TenantContext.ejecutarEn(UUID gimnasioId, Supplier<T> accion)`, que restaura el contexto anterior aunque la acción falle; `protected String IntegracionPostgresBase.tokenPlataforma()`

- [ ] **Step 1: pruebas que fallan:**
  - `entraSinSlug`: `POST /api/auth/plataforma/login` con correo y contraseña responde 200 y rol `ROLE_SUPERADMIN`.
  - `unaCuentaDeUnGimnasioNoEntraPorPlataforma`: 400 `CREDENCIALES_INVALIDAS`, idéntico a una contraseña mala (así responde el login normal).
  - `elSlugReservadoNoSirveEnElLoginNormal`: `gimnasioSlug = "_plataforma"` responde 404 `GIMNASIO_NO_ENCONTRADO`.
  - `ocho fallos seguidos bloquean igual que el login normal`: el noveno intento recibe la respuesta del limitador.
  - `losProcesosNocturnosNoVenLaPlataforma`: `listarGimnasiosActivos()` no la contiene.
  - `ejecutarEn` restaura el contexto tras una excepción, y falla si ya hay una transacción abierta: la sesión de Hibernate conserva el gimnasio con el que se abrió.
  - `laPlataformaNoSaleEnElListadoActual`: `GET /api/gimnasios`, que sigue vivo hasta el PR 3, no la incluye.
- [ ] **Step 2:** correrlas y verlas fallar.
- [ ] **Step 3: implementar.** VA agrega la columna, el índice `ux_gimnasios_plataforma ON gimnasios (es_plataforma) WHERE es_plataforma`, la tabla `enlaces_acceso_generados` (tarea 5) y la fila, con el id fijo: nombre `Plataforma SaasGym`, slug `_plataforma`, correo `plataforma@saasgym.invalid`. El login se expone con `@PostMapping({"/login", "/plataforma/login"})`: mismo método, mismos límites.
- [ ] **Step 4:** correrlas y verlas pasar.
- [ ] **Step 5:** commit.

### Task 4: métricas y suspensión

**Files:**
- Create: `controllers/PlataformaController.java`, `services/PlataformaService.java`, `repositories/MetricasPlataformaRepository.java` (`JdbcTemplate`), `dto/GimnasioPlataformaResponse.java`
- Modify: `security/SecurityConfig.java`
- Test: `integracion/PlataformaGimnasiosIntegracionTest.java`

**Interfaces:**
- Produces: `record GimnasioPlataformaResponse(UUID id, String nombre, String slug, boolean activo, Instant fechaAlta, long sucursales, long sociosRegistrados, long sociosConAccesoHoy, Instant ultimaActividad)`; `List<GimnasioPlataformaResponse> MetricasPlataformaRepository.listar(LocalDate hoy)`; `boolean PlataformaService.cambiarEstado(UUID gimnasioId, boolean activo)`

- [ ] **Step 1: pruebas que fallan:**
  - `cifrasPorGimnasio`: dos gimnasios con datos distintos; cada uno trae las suyas y `sociosConAccesoHoy` coincide con `MembresiaSocioRepository.contarSociosConAcceso(hoy)` ejecutado en ese gimnasio. Incluye un socio suspendido, uno vencido y uno inactivo.
  - `ultimaActividad` es la más reciente entre pago confirmado y asistencia, y `null` si no hay ninguna.
  - `sinDatosPersonales`: los nombres de campo del JSON son exactamente los nueve del record, y el cuerpo no contiene el nombre, correo, teléfono ni cédula de los socios y el personal sembrados.
  - `laPlataformaNoSaleEnLaLista`.
  - `suspendido_nadieEntraYLasSesionesAbiertasCaen`: tras el `PATCH`, el login del admin responde 404 y su token anterior 401 `GIMNASIO_NO_DISPONIBLE`; el otro gimnasio sigue en 200. Al reactivar, el login vuelve a 200 y el token anterior sigue en 401.
  - `noSePuedeSuspenderLaPlataforma`: 404.
  - `noSePuedeSuspenderElGimnasioDeLaPropiaSesion`: 409. Hasta el PR 3 el superadmin todavía vive en Spartan Gym y se quedaría fuera.
  - Con token de ADMIN, RECEPCIONISTA, ENTRENADOR y SOCIO: 403. Sin sesión: 401.
- [ ] **Step 2:** correrlas y verlas fallar.
- [ ] **Step 3: implementar.** `SecurityConfig`: `.requestMatchers("/api/plataforma/**").hasRole("SUPERADMIN")` antes de `anyRequest()`. Las horas guardadas se convierten con `ZoneId.systemDefault()`, como en `SocioCambio`. El log de una suspensión dice quién, qué gimnasio y el estado nuevo.
- [ ] **Step 4:** correrlas y verlas pasar.
- [ ] **Step 5:** commit.

### Task 5: registro y enlace de acceso

**Files:**
- Modify: `services/PasswordResetService.java`, `services/RegistroGimnasioService.java`, `dto/RegistroGimnasioRequest.java`, `dto/RegistroGimnasioResponse.java`, `PlataformaController`, `PlataformaService`, `controllers/GimnasioController.java`, `application.properties`
- Test: `integracion/EnlaceAccesoIntegracionTest.java`, `integracion/AislamientoGimnasiosIntegracionTest.java`

**Interfaces:**
- Consumes: `TenantContext.ejecutarEn`
- Produces: `record EnlaceAcceso(String enlace, Instant vence)`; `EnlaceAcceso PasswordResetService.emitirEnlaceAcceso(UUID usuarioId)`; propiedad `app.plataforma.enlace-acceso-horas=${PLATAFORMA_ENLACE_ACCESO_HORAS:24}`

- [ ] **Step 1: pruebas que fallan:**
  - `elEnlaceSirveUnaVez`: con el token del enlace, `POST /api/auth/reset-password` responde 200, el admin entra con su contraseña nueva y sin que se le exija cambiarla. La segunda vez: error de negocio.
  - `generarOtroAnulaElAnterior`.
  - `olvideMiContrasenaNoAnulaElEnlaceDeAcceso`: `POST /api/auth/forgot-password` es público y hoy invalida los enlaces pendientes. Sin correo en producción, cualquiera que sepa la dirección del dueño podría dejarlo sin el enlace de WhatsApp.
  - `suspenderAnulaLosEnlacesPendientes`: al reactivar hay que generar otro, y el panel lo dice.
  - `generarloCierraLasSesionesDelAdmin`: su token anterior pasa a 401; el de otro administrador del mismo gimnasio sigue en 200.
  - `quedaRegistradoQuienLoGenero`: una fila en `enlaces_acceso_generados` por enlace, también en el alta, con autor, destinatario, gimnasio y fechas. Ninguna columna contiene el token ni su hash.
  - `vencido_noSirve`: se adelanta `fecha_expiracion` por SQL.
  - `gimnasioSuspendido_409`: «Reactiva el gimnasio antes de generar el enlace.» No se crea ningún token.
  - `soloAdministradoresActivosDeEseGimnasio`: 404 para un socio, una recepcionista, un admin inactivo y un admin de otro gimnasio.
  - `elEnlaceNoSaleEnElLog`: con `OutputCaptureExtension`, la salida no contiene el token.
  - `sinHttpsFueraDeLocal_error`: con `reset-password-url` en http, 409 que nombra `APP_WEB_RESET_PASSWORD_URL`. Misma regla que ya usa `NotificacionService` para el correo.
  - `registrarDevuelveEnlaceYNoPidePassword`: 201, el admin no puede entrar hasta usar el enlace y después sí.
- [ ] **Step 2:** correrlas y verlas fallar.
- [ ] **Step 3: implementar.** `enlaces_acceso_generados (id, gimnasio_id, administrador_id, administrador_correo, generado_por, generado_por_correo, generado_en, vence_en)`; las dos cuentas con `ON DELETE SET NULL`, y los correos como texto para que el registro sobreviva. `password_reset_tokens` gana `de_acceso BOOLEAN NOT NULL DEFAULT FALSE` (en VA) para que la solicitud pública no toque los enlaces de acceso. `auth_version` se sube **antes** de copiarla al token; al revés, el enlace nacería muerto. Sacar de `crearYEnviarToken` la parte que crea el token, para que la compartan el correo y `emitirEnlaceAcceso`. En el alta, la cuenta nace con el hash de 32 bytes aleatorios que nadie conoce y `debeCambiarPassword = false`; se deja de llamar a `AvisoCredenciales`. `/api/gimnasios` conserva hasta el PR 3 el `password` opcional para que la web actual siga funcionando.
- [ ] **Step 4:** correrlas y verlas pasar; suite completa.
- [ ] **Step 5:** commit, push y PR.

### PR 3

### Task 6: la cuenta de plataforma se crea al arrancar

**Files:**
- Create: `services/CuentaPlataformaInicial.java` (`ApplicationRunner`)
- Modify: `models/Usuario.java`, los lugares que leen `getRol().getNombre()`, `application.properties`, `render.yaml` (`PLATAFORMA_ADMIN_EMAIL`, `sync: false`), `docs/DEVELOPMENT.md`
- Test: `integracion/CuentaPlataformaInicialIntegracionTest.java`, `models/UsuarioRolTest.java`

**Interfaces:**
- Consumes: `Gimnasio.PLATAFORMA_ID`
- Produces: `String Usuario.nombreRol()`; `enum CuentaPlataformaInicial.Resultado { YA_EXISTIA, CREADA, FALTA_VARIABLE, CORREO_NO_VALIDO, CORREO_EN_USO, SIN_SUPERADMIN, VARIOS_SUPERADMINS, ERROR }`; `Resultado CuentaPlataformaInicial.asegurar(String correo)`

- [ ] **Step 1: pruebas que fallan**, sembrando un superadmin en un gimnasio con una rutina, una venta y un cambio de socio:
  - `conLaVariable_creaLaCuentaYPasaLaActualAAdmin`: la actual conserva id, correo, hash y `gimnasio_id`; rol ADMIN; `auth_version` sube en 1; rutina, venta y cambio siguen apuntando a ella. La nueva está en la plataforma, con el mismo hash, `debe_cambiar_password = TRUE` y sin fila en `personal`.
  - `sinLaVariable_noCambiaNada` y, en el siguiente arranque con ella, `CREADA`.
  - `correoInvalidoOEnUso_noCambiaNada`: el superadmin conserva su rol.
  - `variosSuperadmins_noCambiaNada`; `sinSuperadmin_noCambiaNada`.
  - `segundoArranque_noDuplica`, aunque la variable haya cambiado.
  - `dosArranquesALaVez_creanUnaSola`.
  - `nadaSensibleEnElLog`: con `OutputCaptureExtension`, en todos los casos anteriores la salida no contiene el correo de la variable, el de la cuenta actual ni el hash.
  - `UsuarioRolTest`: SUPERADMIN en la plataforma → `ROLE_SUPERADMIN`; SUPERADMIN en un gimnasio → `ROLE_ADMIN`; los demás, sin cambios.
  - `otroAdminNoPuedeTocarLaCuentaSuperadmin` mientras no exista la de plataforma: 403 al cambiar su contraseña, pedirle un enlace, cambiarle el rol o la sucursal, desactivarla y desbloquearla.
- [ ] **Step 2:** correrlas y verlas fallar.
- [ ] **Step 3: implementar** según la tabla de la sección 5. La inserción va con `JdbcTemplate`: si fuera con Hibernate, su propio log escribiría el error de PostgreSQL con el correo.
- [ ] **Step 4:** correrlas y verlas pasar.
- [ ] **Step 5:** commit.

**Avisos de la revisión del PR 2 para esta tarea:**
- No reemplazar a ciegas `getRol().getNombre()` por `nombreRol()`. `PasswordResetService.emitirEnlaceAcceso` y `validarPermisoGestion`, `PersonalService.protegerSuperadmin` y `DesbloqueoCuentaService` miran el rol real de la cuenta objetivo.
- «Olvidé mi contraseña» escribe en el log el correo que no encuentra. Si alguien prueba ahí el de la plataforma, queda escrito: quitar el correo de esa línea y cubrirlo en `nadaSensibleEnElLog`.

### Task 7: el superadmin fuera de los gimnasios

**Avisos de la revisión del PR 2 para esta tarea:**
- El login de plataforma también rechaza a quien no sea SUPERADMIN; si no, entraría con 200 y recibiría 401 en todo.
- Con una sesión de plataforma abierta, ese login hoy acepta la cuenta de cualquier gimnasio, por el acceso raíz; y `POST /api/personal/registrar` puede crear un ADMIN dentro de la plataforma. Los dos se cierran aquí, cada uno con su prueba.
- También cambian `TenantContextTest` (usa `allowRootAccess` e `isRoot`) y `LoginPlataformaIntegracionTest.noSaleEnElListadoDeGimnasiosDeHoy` (usa `/api/gimnasios`).
- Nadie podrá desbloquear la cuenta de plataforma si alguien falla a propósito su contraseña: hay que esperar 15 minutos. Documentarlo o darle una salida.

**Files:**
- Modify: `security/SecurityConfig.java`, `JwtAuthenticationFilter.java`, `TenantContext.java`, `TenantIdentifierResolver.java`, `services/TenantLookupService.java`; los 21 controladores de la sección 3 y las decisiones por rol listadas allí
- Delete: `controllers/GimnasioController.java`; `password` de `RegistroGimnasioRequest`
- Test: `security/SuperadminFueraDelGimnasioTest.java`, `integracion/AislamientoGimnasiosIntegracionTest.java`, `security/CriteriosSprint2Test.java`, `PersonalServiceSuperadminTest`, `DesbloqueoCuentaServiceTest`

**Interfaces:**
- Consumes: `Gimnasio.PLATAFORMA_ID`, `Usuario.nombreRol()`, `tokenPlataforma()`
- Produces: `TenantContext` sin `allowRootAccess` ni `isRoot`

- [ ] **Step 1: pruebas que fallan:**
  - `ningunEndpointDeGimnasioAdmiteAlSuperadmin`: recorre **todos** los endpoints registrados en `RequestMappingHandlerMapping`, salvo `/api/plataforma/**`, `/api/auth/**`, `/error` y los tres `GET` públicos, y exige 403 en cada uno. Un controlador futuro queda cubierto solo.
  - `ningunPreAuthorizeNombraAlSuperadmin`: por reflexión, sobre los mismos métodos.
  - `losDemasRolesNoEntranAPlataforma`: cada endpoint de `/api/plataforma/**` con los otros cuatro roles, 403.
  - `superadminDentroDeUnGimnasio_soloEsAdminDeEseGimnasio`: 200 en `/api/socios` con los socios de su gimnasio y ninguno de otro; 403 en `/api/plataforma/gimnasios`. A la inversa, una cuenta que no sea SUPERADMIN dentro de la plataforma: 401.
  - `elAdminNoVeLaCuentaDePlataforma`: no está en `GET /api/personal` y su id responde 404 en cambiar rol, desactivar, contraseña y desbloquear.
  - `CriteriosSprint2Test`: el superadmin cambiando un rol pasa de 200 a 403.
- [ ] **Step 2:** correrlas y verlas fallar.
- [ ] **Step 3: implementar.** `anyRequest()` pasa a `AuthorizationManagers.allOf(authenticated(), not(hasRole("SUPERADMIN")))`. Los permisos de la sesión salen de `Usuario.nombreRol()`. `JwtAuthenticationFilter` rechaza una cuenta de la plataforma que no sea SUPERADMIN. Quitar el acceso raíz y las ramas por superadmin que quedan sin uso.
- [ ] **Step 4:** correrlas y verlas pasar; suite completa. Actualizar los comentarios de `criterios-aceptacion.yml` y las menciones de `docs/REVISION_DISCREPANCIAS.md`.
- [ ] **Step 5:** commit, push y PR. La descripción empieza con «No sincronices el fork hasta mergear también el PR 4» e incluye los pasos de la sección 7.

### PR 4

### Task 8: panel `/plataforma`

**Contrato que dejó el PR 2:** el alta devuelve `enlaceAcceso` y `enlaceVence`; restaurar el acceso devuelve `enlace` y `vence`. Las fechas van en UTC y la web las muestra en la hora del gimnasio.

**Files:**
- Create: `src/pages/Plataforma/PlataformaLayout.jsx`, `AccesoPlataforma.jsx`, `GimnasiosPlataforma.jsx`, `RegistrarGimnasio.jsx`, `EnlaceAcceso.jsx`; `src/utils/rutasPorRol.ts`
- Modify: `App.jsx`, `services/api.ts`, `CambiarContrasena.jsx`, `RestablecerContrasena.jsx`, `Login.jsx`
- Delete: `pages/Admin/sub_pages/Gimnasios.jsx` y su prueba (el formulario pasa a `RegistrarGimnasio.jsx`, sin contraseña)
- Test: una prueba por página, `App.test.jsx`, `api.test.ts`

**Interfaces:**
- Produces: `rutaInicio(rol: string): string`, `rutaAcceso(rol: string): string`; `authApi.loginPlataforma(email, password)`; `plataformaApi.{listar, registrar, cambiarEstado, administradores, enlaceAcceso}`

- [ ] **Step 1: pruebas que fallan:**
  - `/plataforma/acceso` pide solo correo y contraseña, y al entrar lleva a `/plataforma` (o a `/cambiar-contrasena` si toca).
  - Superadmin en `/admin`, `/admin/rutinas` o `/recepcion` → `/plataforma`. Admin en `/plataforma` → `/admin`. Sin sesión en `/plataforma` → `/plataforma/acceso`.
  - Un 401 con sesión de superadmin lleva a `/plataforma/acceso`, no a `/login`.
  - La lista muestra los ocho datos de cada gimnasio y «Sin actividad» cuando `ultimaActividad` es `null`.
  - Suspender pide confirmación dentro de la página, con el nombre del gimnasio; cancelar no llama a la API.
  - Restaurar acceso: se elige al administrador, aparece el enlace con «Copiar», su vencimiento y «Se muestra una sola vez». Un 409 enseña el mensaje de la API.
  - `RestablecerContrasena` termina en `/login?gimnasio=<slug>`, para que el dueño no tenga que adivinar su slug.
- [ ] **Step 2:** correrlas y verlas fallar.
- [ ] **Step 3: implementar** con los componentes y clases que ya usa `/admin`. El layout de plataforma no carga la marca ni las sucursales de ningún gimnasio. El enlace no se guarda en `localStorage`.
- [ ] **Step 4:** correrlas y verlas pasar.
- [ ] **Step 5:** commit.

### Task 9: `/admin` sin plataforma

**Files:**
- Modify: `App.jsx`, `AdminLayout.jsx`, `Rutinas.jsx`, `Login.jsx`, `types/domain.ts` y sus pruebas

- [ ] **Step 1: pruebas que fallan:** el menú no tiene «Gimnasios» con ningún rol; las rutas de `/admin`, `/recepcion` y `/pantalla-asistencia` no admiten `ROLE_SUPERADMIN`.
- [ ] **Step 2:** correrlas y verlas fallar.
- [ ] **Step 3: implementar.** `ROLE_SUPERADMIN` queda solo en `types/domain.ts`, `rutasPorRol.ts` y las rutas de plataforma.
- [ ] **Step 4:** correrlas y verlas pasar; revisión visual en tema claro, oscuro y pantalla estrecha con datos simulados.
- [ ] **Step 5:** commit, push y PR. La descripción recuerda que ahora sí se sincroniza el fork, una sola vez y con los dos PR dentro.

---

## 7. Paso a producción, para Gabo

**Antes de sincronizar el fork con los PR 3 y 4**

1. En Neon, crear una rama de la base como copia de seguridad.
2. Correr este SQL, que solo lee:

```sql
-- Cuentas superadmin y qué apunta a ellas
SELECT u.id, u.email, u.activo, g.slug,
       (SELECT count(*) FROM personal p WHERE p.usuario_id = u.id)          AS ficha,
       (SELECT count(*) FROM rutinas r WHERE r.entrenador_id = u.id)        AS rutinas,
       (SELECT count(*) FROM ventas_productos v WHERE v.vendedor_id = u.id) AS ventas,
       (SELECT count(*) FROM socio_cambios c WHERE c.actor_id = u.id)       AS cambios
FROM usuarios u
JOIN roles r2 ON r2.id = u.rol_id
JOIN gimnasios g ON g.id = u.gimnasio_id
WHERE r2.nombre = 'ROLE_SUPERADMIN';

-- Administradores activos por gimnasio
SELECT g.slug, count(u.id) FILTER (WHERE r.nombre = 'ROLE_ADMIN' AND u.activo) AS admins
FROM gimnasios g
LEFT JOIN usuarios u ON u.gimnasio_id = g.id
LEFT JOIN roles r ON r.id = u.rol_id
GROUP BY g.slug;
```

   Lo esperado es una sola cuenta superadmin, y activa. Si hay más de una, avisar antes de seguir: la API no crearía la de plataforma.
3. En Render, agregar `PLATAFORMA_ADMIN_EMAIL` con un correo que no use ninguna cuenta del sistema, y confirmar que `APP_WEB_RESET_PASSWORD_URL` empieza por `https://` y apunta a la web de producción.

**Día del cambio**

4. Mergear el PR 3 y el PR 4. **No sincronizar el fork hasta tener los dos.**
5. **Cerrar sesión** en la web en todos los navegadores donde esté abierta la cuenta superadmin. Después, sincronizar el fork y esperar a Render y a Vercel. En el log de Render debe decir que la cuenta de plataforma se creó. Las sesiones de la cuenta actual se cierran.
6. Entrar en `/login` como siempre: slug `spartan-gym`, mismo correo, misma contraseña. Ahora es **Administrador**. No necesita contraseña nueva ni enlace.
7. Entrar en `/plataforma/acceso` con el correo de la variable y esa misma contraseña. Pide cambiarla: elegir una distinta.
8. Comprobar: Spartan Gym aparece con sus cifras; en Personal y en Rutinas no hay ningún superadmin; las rutinas anteriores conservan su entrenador.

**Si algo sale mal**

- Falla solo la plataforma: el gimnasio sigue operando. Se corrige con calma.
- Hay que volver atrás el PR 3: se revierte el código. La cuenta sigue siendo ADMIN y Spartan Gym funciona. Las migraciones no se deshacen ni estorban. Pero el código anterior devuelve el acceso raíz a cualquier SUPERADMIN: antes de revertir hay que desactivar la cuenta de plataforma en Neon.
- El log dice que la cuenta de plataforma no se creó: el aviso explica el motivo. Se corrige la variable y se reinicia el servicio. Mientras tanto, la cuenta actual sigue administrando Spartan Gym. Si un navegador se queda en `/plataforma` con «No se pudo cargar la lista de gimnasios», tiene la sesión de antes: cerrar sesión y entrar por `/login`.

**Para un gimnasio que ya existe y cuyo dueño perdió la contraseña:** `/plataforma` → el gimnasio → Restaurar acceso → elegir al administrador → copiar el enlace → enviarlo por WhatsApp. La vista previa de WhatsApp no gasta el enlace: solo se consume al guardar la contraseña nueva.

## 8. Fuera de alcance

- Crear más superadmins desde el panel, ver en pantalla el registro de enlaces generados (queda en la base) y borrar gimnasios.
- Reactivar personal desactivado: hoy no existe esa función.
- La biblioteca de ejercicios es común a todos los gimnasios, y un admin o entrenador de cualquiera puede agregar ejercicios que ven todos. Ya es así hoy y no lo cambia este plan, pero conviene decidirlo antes de tener más clientes.
