# Arquitectura — SaasGym

Así está hoy (23-dic-2026). Varios gimnasios comparten la misma API y la misma base de datos, y cada uno ve solo lo suyo.

## Componentes
- `SpartanGymWeb`: React 19, Vite, Tailwind; administración, recepción, página pública de cada gimnasio y panel de plataforma.
- `SpartanGymApp`: Android Kotlin/Compose para socios y entrenadores.
- `SpartanGymAPI`: Spring Boot 4, Java, seguridad JWT y lógica de negocio.
- PostgreSQL: fuente de verdad para usuarios, membresías, pagos, inventario y asistencias. Los cambios de esquema van por Flyway (`docs/MIGRACIONES.md`).

## Separación por gimnasio
Hay una sola base y un solo esquema. Cada gimnasio es una fila de `gimnasios` y sus datos llevan `gimnasio_id` (desde la V5). La separación la hace la API; la base no tiene seguridad por filas.

**Qué gimnasio atiende cada petición** (`TenantContextFilter`, que lo deja en `TenantContext`):
- Con sesión, el que viene en el token.
- Sin sesión (entrar, registrarse, recuperar la contraseña, marca y página pública), el del código del gimnasio: cabecera `X-Gimnasio-Slug`, o `gimnasioSlug` al iniciar sesión.
- Sin ninguno, un identificador en cero que no coincide con ningún gimnasio.
- Si el gimnasio está suspendido, la sesión se corta (401) y lo público responde que no está disponible (403).

**Cómo se filtran los datos:**
- Las entidades con datos de un gimnasio llevan `@TenantId`: Hibernate filtra las consultas y pone el `gimnasio_id` al guardar.
- Sin `@TenantId` quedan `Gimnasio` (es el propio gimnasio), `Rol`, la biblioteca de ejercicios (`Ejercicio` y `GrupoMuscular`, común a todos) y `PaginaGimnasio`, cuya clave es el `gimnasio_id`.
- El SQL escrito a mano (consultas nativas y `JdbcTemplate`) no pasa por `@TenantId`: cada una tiene que filtrar por `gimnasio_id`.
- Los procesos programados recorren los gimnasios activos y fijan cada uno antes de trabajar.
- El superadmin no pertenece a ningún gimnasio: entra por `/plataforma`, donde sí se cruzan gimnasios.

**Sucursales:** el administrador ve todas; recepción y entrenadores, solo la suya (`AlcanceSucursal`). Quien no tiene sucursal asignada ve todas. La cabecera `X-Sucursal-Id` solo filtra la pantalla, nunca autoriza.

Una entidad o consulta nueva con datos de un gimnasio necesita una prueba con dos gimnasios.

## Envíos que no se repiten
Asignar una rutina, cobrar o renovar una membresía, vender, hacer o confirmar un pedido y anotar en Finanzas aceptan la cabecera `Idempotency-Key` (`EnviosUnicos`). La clave vale por gimnasio y usuario y se guarda en la misma transacción que el cambio: un reintento recibe la respuesta de la primera vez con la cabecera `Idempotency-Replayed` (la web avisa que ya estaba guardado), y la misma clave con otros datos responde 409. Sin cabecera todo funciona como antes. Las claves se borran a los siete días.

## Redis opcional para el flujo QR web
La API ofrece `QrWebSessionStore` con backend `memory` (valor predeterminado compatible con la instalación actual) y `redis` (sesiones compartidas entre réplicas).
Configurar `APP_QR_SESSION_STORE=redis` y `SPRING_DATA_REDIS_URL=redis://...` o `rediss://...` cuando haya una instancia Redis disponible. Nunca guardar credenciales en el repositorio. Las sesiones se mantienen hasta diez minutos tras la expiración del QR para permitir consultar estados. Las asistencias definitivas y la prevención de reutilización permanecen en PostgreSQL. No se debe usar almacenamiento en memoria con múltiples réplicas.

No hay cache general de reportes ni colas.

## Seguridad
- Fuera del perfil `local`, la API no arranca sin `JWT_SECRET` y `ATTENDANCE_QR_SECRET` propios (`SecretosDeArranque`).
- El límite de intentos se guarda en PostgreSQL, así que vale con varias réplicas.
- Las ventas bloquean las filas de stock mientras descuentan.
- Un pago solicitado por el socio queda pendiente hasta que se valida.

## Antes de escalar
Medir, añadir índices y observabilidad. Los procesos programados no se coordinan entre réplicas: hay que resolverlo antes de correr más de una. Redis no sustituye PostgreSQL ni corrige consultas ineficientes.
