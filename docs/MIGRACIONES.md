# Migraciones de base de datos (Flyway)

La API aplica sola los cambios de base de datos al arrancar. Ya no se corre SQL a mano en Neon.

## Dónde están

`SpartanGymAPI/src/main/resources/db/migration/`

| Archivo | Contenido |
|---|---|
| `V1__esquema_inicial.sql` | Esquema completo (antes `gimnasio_schema.sql`). |
| `V2__biblioteca_ejercicios.sql` | Biblioteca de 536 ejercicios con GIF. |
| `V3__seguridad_transferencias.sql` | Sesiones (`auth_version`), ajustes de stock, reservas y vencimiento de pedidos, cuentas bancarias y pagos por transferencia. |
| `V4__correo_ejemplo_saasgym.sql` | Cambia el correo de ejemplo de la configuración a `admin@saasgym.com` (solo si no se había personalizado). |
| `V5__gimnasios.sql` | Crea los gimnasios, asigna los datos existentes a Spartan Gym y añade el aislamiento por gimnasio. |
| `V6__clave_temporal_y_cedula.sql` | Añade el cambio obligatorio de contraseña y la cédula del socio. |
| `V7__sucursal_principal.sql` | Marca la sucursal principal y limita a una por gimnasio. |
| `V8__limites_intentos_persistentes.sql` | Persiste en PostgreSQL los intentos de autenticación y recuperación de contraseña. |
| `V9__edicion_socio.sql` | Agrega la dirección del socio y el historial de quién editó sus datos (`socio_cambios`). |
| `V10__sucursal_principal_existente.sql` | A cada gimnasio que no tenía sucursal principal le marca una (la operativa con más socios). |
| `V11__lecturas_notificaciones_por_usuario.sql` | Guarda por usuario quién leyó cada notificación global. |
| `V12__plan_membresia_siguiente.sql` | Permite elegir un plan para el siguiente período y almacenar renovaciones pagadas como programadas. |
| `V42__cadenas.sql` | Puestos con permisos, historial de cambios, claves de puertas y sistemas, y facturas fiscales con su numeración. No cambia datos que ya estén. |
| `V41__importar_congelar_y_clases.sql` | Socios importados, membresías congeladas, clases con reservas y el enlace de pago de cada cuenta. Una membresía importada no tiene cobro. |
| `V40__correos_pendientes_incidentes_y_segundo_factor.sql` | Correos por reintentar, errores del servidor, registro de respaldos, código al entrar en la plataforma y avisos de suscripción enviados. |
| `V39__anulaciones_y_cierre_de_caja.sql` | Quién cobró y en qué sucursal, anulaciones y cierres de caja. A los cobros de antes les pone la sucursal del socio. |
| `V34__ejercicios_y_nombres_de_rutina.sql` | Animación para cinco ejercicios antiguos, quita la de `0179`, seis nombres con menos paréntesis y «Definición» con tilde en los nombres de rutinas. No borra ni une nada. |
| `V33__rutinas_quitadas.sql` | `rutinas.quitada_en`: una rutina quitada deja de verse sin borrar su historial. |
| `V32__envios_procesados.sql` | Claves de envío (`Idempotency-Key`) para que un reintento no se guarde dos veces. |
| `V31__pagina_gimnasio.sql` | Lo que cada gimnasio cambia de su página pública. No crea filas: las páginas que ya existen quedan igual. |
| `V30__animaciones_ejercicios.sql` | Cambia los GIF de la biblioteca por animaciones CC0. Solo toca `ejercicios.gif_url`; ver `ANIMACIONES.md`. |
| `V29__suscripciones.sql` | Lo que cada gimnasio paga a la plataforma: precio, extras, pagos, movimientos del vencimiento e historial. No crea filas: los que ya existen quedan sin cobro. |
| `V24__gimnasio_plataforma.sql` | Fila reservada de la plataforma en `gimnasios`, marca de los enlaces de acceso y registro de quién generó cada uno. |
| `V27__moneda_gimnasio.sql` | Moneda de cada gimnasio en `gimnasios.moneda` (NIO o USD). Los deja a todos en NIO. |
| `V28__moneda_guardada_gimnasio.sql` | Copia a `gimnasios.moneda` la moneda que cada gimnasio tenía en su configuración. |

La tabla resume las principales; la lista completa es la carpeta.

Flyway guarda en la tabla `flyway_schema_history` qué versiones ya aplicó. Al arrancar, corre en orden solo las que falten. Si una falla, la API no arranca y Render mantiene la versión anterior.

## Cómo hacer un cambio de base

1. Crea un archivo **nuevo** con el número siguiente (`V<número>__descripcion_corta.sql`, dos guiones bajos; mira la carpeta y los PR abiertos para no repetirlo).
2. Escribe ahí el SQL (`ALTER TABLE ...`, `CREATE TABLE ...`, `INSERT ...`).
3. Ajusta las entidades Java que correspondan.
4. Abre el PR. La CI levanta un PostgreSQL vacío y corre **todas** las migraciones: si el SQL tiene un error, el PR sale en rojo.
5. Al desplegar, Render arranca la API y Flyway aplica las migraciones pendientes en producción. No hay que hacer nada más.

## Reglas

- **Nunca edites una migración que ya está en `main`.** Flyway guarda una huella de cada archivo; si cambia, la API se niega a arrancar. Para corregir algo, crea una migración nueva.
- **Una migración por PR**, con número único. Si dos PRs usan el mismo número, el segundo en entrar se renumera antes de mergear.
- **No metas datos de ejemplo** (productos, socios de prueba) en migraciones: llegarían a cada gimnasio nuevo. Los datos de ejemplo van en scripts aparte para entornos locales.
- Los cambios grandes o riesgosos (borrar columnas, cambiar tipos) se hacen en dos pasos: primero agregar lo nuevo, después de desplegar quitar lo viejo.

## Bases que ya existían

- **Producción (Neon):** ya tenía aplicados V1 y V2 a mano. La primera vez que arranque con Flyway, la marca como versión 2 (`baseline`) **sin ejecutar nada** y desde ahí aplica V3 en adelante.
- **Tu base local:** si está al día con producción, funciona igual. Si está atrasada, lo más simple es borrarla y crear una vacía: Flyway la arma completa al arrancar.

## Desactivarlo

`FLYWAY_ENABLED=false` lo apaga (solo para emergencias). Las pruebas sin base real lo tienen apagado; las de integración con PostgreSQL lo usan para armar su base.

## Carpeta `SpartanGymAPI/migrations/`

Histórico de los scripts que se corrían a mano hasta el 19-nov-2026. Ya están incluidos en V1 y V2; **no agregues archivos nuevos ahí**.
