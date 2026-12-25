# Estado del proyecto

Actualizado: 25-dic-2026. Empieza por aquí si retomas el trabajo sin contexto.

## Qué es

SaasGym administra gimnasios. Varios gimnasios usan la misma instalación y cada uno ve solo lo suyo.

| Parte | Carpeta | Con qué | Versión |
| --- | --- | --- | --- |
| API | `SpartanGymAPI` | Java (se compila con JDK 21, genera Java 17), Spring Boot 4.0.11, PostgreSQL, Flyway | sin numerar |
| Web | `SpartanGymWeb` | React 19, Vite, Tailwind, Vitest | sin numerar |
| App Android | `SpartanGymApp` | Kotlin, Compose, Room, Android 7 o superior | 1.3 (`versionCode` 4) |

**Base de datos:** `main` llega a la migración V35. La siguiente libre es la V36, pero es del PR abierto [#106](https://github.com/JORGECUBILLO24/SaasGym/pull/106): mira los PR abiertos antes de numerar.

## Qué está en producción

- Repo del equipo: [JORGECUBILLO24/SaasGym](https://github.com/JORGECUBILLO24/SaasGym). Ahí se hacen las ramas y los PR.
- Producción sale del fork [THEGABOALE/SaasGym](https://github.com/THEGABOALE/SaasGym): Render (API) y Vercel (web) despliegan su `main`. La base está en Neon.
- El fork va por el #104. **Faltan por publicar el #103 y el #105**, que ya están en el `main` del equipo.
- La base de producción está en la V35, confirmado en el log de Render del 24-dic a las 2:29 a. m. (de la V34 a la V35, sin errores).

### Publicar

1. Si hay migración nueva: respaldo en Neon.
2. Merge del PR en el `main` del equipo.
3. **Sync fork** en `THEGABOALE/SaasGym`.
4. Revisar el log de Render (Flyway y arranque) y que Vercel termine. Render solo redespliega si cambió `SpartanGymAPI`.

La API se publica antes de repartir una app que dependa de ella.

## Qué falta para la v1.0

- Publicar en producción lo que está en `main` (#103 y #105).
- Probar la app 1.3 en un teléfono físico. El APK está en el borrador `apk-prueba` del fork; no se publica.
- Crear la etiqueta `v1.0`.

Los PR abiertos #106, #107 y #108 quedan para la v1.1.

## PR aprobados, sin mergear

En este orden, sin migración nueva:

1. [#109](https://github.com/JORGECUBILLO24/SaasGym/pull/109): documentación de entrega.
2. [#137](https://github.com/JORGECUBILLO24/SaasGym/pull/137): las cuentas de socio que crea el personal piden cambiar la contraseña al entrar, el socio recibe un aviso si el personal se la cambia, cada administrador cambia la suya, y check-in e inicio del socio siguen la sucursal de quien atiende.
3. [#138](https://github.com/JORGECUBILLO24/SaasGym/pull/138) (v1.1): administración asigna la sucursal de cada socio, Socios y Personal muestran quién no la tiene, y recepción y entrenadores la necesitan al crearse o editarse.

Después de publicar el #138: asignar sucursal a quien salga en el filtro «Sin sucursal» de Socios y de Personal.

El #107 choca en `Usuarios.jsx` con el #137, en una línea de `import`: se conservan las dos.

## Pendiente

Está en los issues; no se repite aquí.

- [Todos los abiertos](https://github.com/JORGECUBILLO24/SaasGym/issues)
- [v1.1 · pulido](https://github.com/JORGECUBILLO24/SaasGym/issues?q=is%3Aopen+milestone%3A%22v1.1+%C2%B7+pulido%22)
- [Para vender](https://github.com/JORGECUBILLO24/SaasGym/issues?q=is%3Aopen+milestone%3A%22Para+vender%22)

Lo de prioridad alta:

- v1.1: [#110](https://github.com/JORGECUBILLO24/SaasGym/issues/110), [#111](https://github.com/JORGECUBILLO24/SaasGym/issues/111), [#126](https://github.com/JORGECUBILLO24/SaasGym/issues/126).
- Para vender: [#113](https://github.com/JORGECUBILLO24/SaasGym/issues/113), [#114](https://github.com/JORGECUBILLO24/SaasGym/issues/114), [#115](https://github.com/JORGECUBILLO24/SaasGym/issues/115), [#135](https://github.com/JORGECUBILLO24/SaasGym/issues/135).

## Decisiones

| Decisión | Por qué |
| --- | --- |
| PostgreSQL en Neon, no Supabase | La API ya resuelve sesiones, permisos y separación por gimnasio; solo hace falta un PostgreSQL. Neon permite sacar un respaldo antes de migrar. |
| `Idempotency-Key` en PostgreSQL, no en Redis | La clave se guarda en la misma transacción que el cobro: o quedan las dos cosas o ninguna. |
| Sin Redis mientras haya una sola instancia | Sería otro servicio que mantener sin ganar nada. Con dos o más instancias se necesita para las sesiones del QR (la opción ya existe, ver `ARCHITECTURE.md`). |
| Las calorías siempre se muestran como aproximadas | Salen de fórmulas, tablas y estimaciones, no de una medición. |

## Límites conocidos

- El servidor gratis de Render se duerme y el primer pedido tarda. La web y la app esperan y reintentan.
- Una sola instancia: lo que vive en memoria se pierde al reiniciar.
- La app no manda notificaciones del teléfono; los avisos se abren con la campana de Inicio.
- En la app, el avance a medias de un ejercicio cuenta las series guardadas en ese teléfono.
- La app 1.2 ya instalada muestra marcados los dos días de un ejercicio repetido hasta recargar.
- Sin probar: Redis en local, entrar con Google, correo por Brevo y la web en un iPhone.

## Lo hecho

- **Base:** API con JWT, datos separados por gimnasio, migraciones automáticas, pagos, membresías, tienda con pedidos e inventario por sucursal.
- **Plataforma:** panel aparte para gimnasios, suscripciones y suspensión (V29).
- **Web:** administración, recepción (panel rediseñado en el #103), finanzas, página pública editable por cada gimnasio.
- **App:** rutinas por días con animación, entrenar sin señal, QR, chat, comidas y progreso.
- **Antes de la 1.0:** reintentos sin duplicar, quitar rutinas, un ejercicio en dos días (#102), app que espera al servidor dormido (#104), firma de autores (#105).

## Cómo se trabaja

Reglas y comandos en [`AGENTS.md`](../AGENTS.md). Más detalle en [`DEVELOPMENT.md`](DEVELOPMENT.md), [`MIGRACIONES.md`](MIGRACIONES.md) y [`ARCHITECTURE.md`](ARCHITECTURE.md). Diseño de cada bloque grande en `plan-*.md`.
