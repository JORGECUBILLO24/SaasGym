# Suscripciones de los gimnasios

Lo que cada gimnasio le paga a la plataforma: precio, plan con sus límites, prueba, pagos y suspensión por falta de pago. Este documento cubre la API; la pantalla de `/plataforma` y el aviso en `/admin` van en otra rama. Los montos, correos y fechas de los ejemplos son inventados.

## Reglas

El vencimiento es el **último día pagado** (o el último de la prueba). Ese día se trabaja normal.

| Días que faltan | Estado |
| --- | --- |
| Sin fecha | `SIN_COBRO` |
| 8 o más | `AL_DIA`, o `PRUEBA` si está en prueba |
| 7 a 0 | `POR_VENCER` |
| −1 a −3 | `VENCIDO` (margen: todo sigue funcionando) |
| −4 o menos | `SUSPENDIDO_POR_PAGO` |

- El estado **no se guarda**: se calcula con la fecha de hoy en la zona del gimnasio (`APP_ZONA_HORARIA`). No depende de una tarea programada, porque la API se duerme en Render.
- A los 30 días suspendido se marca `porDarDeBaja`. Es solo una marca: nunca se borra nada.
- Un gimnasio nuevo empieza con 30 días de prueba. Los que ya existían no tienen fila en `suscripciones`, y sin fila es `SIN_COBRO`: ninguno puede suspenderse al desplegar.
- El total es el precio base más los extras. Los extras son solo dinero: lo que el gimnasio puede usar lo decide su [plan](#planes).
- La suspensión manual (`gimnasios.activo = false`) y la de pago son independientes. Un pago no quita la manual, y reactivar a mano no quita la de pago.

### Desde cuándo cuenta un pago

- Al día, por vencer o en el margen: se suma al vencimiento que tenía. Los días de margen ya los usó.
- Suspendido o sin cobro: cuenta desde el día en que se registra. El tiempo cerrado no se le cobra.
- Los días de regalo siguen la misma regla.
- Los meses conservan el día: quien vence el 31 pasa por el 28 de febrero y vuelve al 31 de marzo.

### Anular un pago

Se repasan en orden todos los movimientos (fechas fijadas, días y pagos) sin el anulado. Por eso los pagos y los días posteriores se conservan. Una fecha fijada a mano manda sobre lo anterior: anular un pago de antes de esa fecha no la mueve. Vale también si se fija la misma fecha que ya tenía.

Si al anular, o al fijar una fecha, el gimnasio queda suspendido en ese momento, la API responde `409 CONFIRMAR_SUSPENSION` y no guarda nada. Se repite con `confirmarSuspension: true`.

Para corregir un pago mal anotado, primero se registra el correcto y después se anula el malo. En ese orden el gimnasio no pasa por la suspensión, y el `detail` del 409 al anular lo recuerda.

### Reembolsar un pago

Es para el dinero que sí se cobró y se devolvió; anular es para lo que se anotó mal. El sistema solo lo anota: no mueve dinero.

- Se devuelve todo o una parte, en una o varias veces, sin pasar de lo pagado. Va en la moneda del pago.
- Se elige cuántos meses de servicio se le quitan, desde 0. El vencimiento se recalcula como al anular.
- Aunque se devuelva todo, el gimnasio sigue con cobro: no vuelve a «sin cobro».
- Si queda suspendido en ese momento, también pide `confirmarSuspension`.
- Un pago con un reembolso vigente no se puede anular: primero se anula el reembolso, y con eso recupera sus meses.

### Descuentos y promociones

Una **promoción** es una oferta para varios: un porcentaje o un monto al mes, por unos meses o sin fin, para un plan o para cualquiera, con fechas en que se ofrece. Un **descuento especial** es de un solo cliente.

- El descuento va sobre el precio base más los extras, y nunca deja el total bajo cero.
- Los meses cuentan desde que termina lo que ya tiene pagado. Suspendido o sin cobro, desde hoy.
- Al darla se copia: cambiar, retirar o eliminar la promoción no le cambia el trato a quien ya la tiene.
- Cada cliente lleva un solo descuento; otro lo reemplaza.
- Un monto fijo se quita solo si cambia la moneda de cobro, y queda en el historial.

### Suspendido por pago

Nadie usa nada, ni en la web ni en la app.

| Quién o qué | Respuesta |
| --- | --- |
| Login o Google con credenciales correctas, dueño (`ROLE_ADMIN`) | `403 SUSCRIPCION_VENCIDA`: debe renovar |
| Login o Google con credenciales correctas, los demás | `403 GIMNASIO_NO_DISPONIBLE`, sin hablar de pagos |
| Credenciales incorrectas | La de siempre: no revela que está suspendido |
| Sesión abierta del dueño | `401 SUSCRIPCION_VENCIDA` en la siguiente petición |
| Sesión abierta de los demás | `401 GIMNASIO_NO_DISPONIBLE` |
| Registro, códigos del correo, olvidé/restablecer contraseña y demás rutas públicas | `403 GIMNASIO_NO_DISPONIBLE` |
| `GET /api/configuracion` por slug (nombre, logo y colores) | Sigue, para pintar el inicio de sesión |

El login responde 403 porque la app instalada traduce cualquier 400 o 401 a «Correo o contraseña incorrectos». Al reactivarse, las sesiones de antes no reviven: cada quien vuelve a entrar.

La app deja entrenar sin conexión a quien se le venció la sesión. Si el gimnasio se quedó sin servicio, no: al enterarse saca a quien esté entrenando y oculta esa entrada hasta el próximo inicio de sesión correcto. Las series sin subir se quedan en el celular y se suben al volver a entrar.

## Página principal

Lo que cualquiera ve en `/` se escribe en `/plataforma`:

- **Planes:** solo los marcados «Se ve en la página principal» y que se ofrecen. Los demás son planes especiales, para darlos a mano. Ningún plan nace público.
- **Promociones:** cada plan lleva la anunciada que más le rebaja hoy.
- **Contacto:** WhatsApp o correo. Sin ninguno no salen los botones de pedir un plan o una demo.
- **Política de reembolso:** en `/reembolsos`, cuando se publica. No se puede publicar vacía ni con algo entre `[corchetes]`, que es lo que falta decidir en el borrador.

## Planes

Un plan dice cuánto cuesta al mes, hasta cuánto deja crear y qué partes incluye. Se crean y se cambian en `/plataforma/planes`; ninguno viene puesto.

- **Sin plan no hay límites** y se usa todo. Los gimnasios que ya existían quedan así hasta que se les asigne uno.
- Un máximo vacío es «sin límite».
- A un gimnasio se le puede dar más (sucursales, personal, socios o partes) sin cambiarle el plan. Eso no toca el precio: si se cobra, se agrega un extra.
- **Nada se borra al bajar de plan.** Quien ya pasa del límite conserva lo que tiene; solo no puede agregar.

| Límite | Qué cuenta | Cuándo se revisa |
| --- | --- | --- |
| Sucursales | Las del gimnasio | Al crear una |
| Personal | Cuentas activas, con administradores | Al crear una cuenta |
| Socios | Los que tienen membresía vigente | Al registrar a uno nuevo. Renovar nunca se bloquea |

| Parte | Lo que se bloquea sin ella |
| --- | --- |
| `TIENDA` | Cambiar el inventario, vender y pedir. El catálogo de la app llega vacío. Cancelar un pedido pendiente sigue |
| `FINANZAS` | Registrar, cambiar o quitar movimientos |
| `REPORTES` | Descargar reportes |
| `RUTINAS` | Crear, cambiar y asignar. El socio sigue marcando sus ejercicios |
| `PAGINA` | Personalizar la página. Se muestra con el diseño básico |
| `COMIDAS_IA` | Analizar una comida |

La API bloquea los cambios, no las consultas, y la web además esconde esas pantallas. Socios, membresías, entrada con QR, personal, sucursales y mensajes van en todos los planes.

Al cambiar el precio de un plan se elige si alcanza a quienes ya lo tienen. Solo cambia a los que pagan el precio del plan: un precio especial se conserva. Un plan que alguien tiene no se elimina, pero se puede dejar de ofrecer.

## Entrada: una por día

- La primera entrada del día crea la asistencia. Si el socio vuelve el mismo día, pasa otra vez y **no se cuenta otro día**: ni en asistencias ni en rachas ni en reportes.
- Mientras la membresía esté vigente puede entrar las veces que quiera. Si vence o se suspende, deja de pasar aunque haya entrado más temprano.
- El día es el de `APP_ZONA_HORARIA`.
- Cada código QR sirve una sola vez, también al reingresar (`asistencia_reingresos`).
- La respuesta trae `reingreso: true` y dice a qué hora había entrado.
- Las visitas repetidas de antes de este cambio siguen en el historial.

## Contrato

Todo lo de `/api/plataforma/**` es solo de `ROLE_SUPERADMIN`. Los errores llegan como `application/problem+json` con `codigo` y `detail`. Una fecha es `AAAA-MM-DD`; un instante, ISO en UTC. Un gimnasio que no existe, o la propia plataforma, da `404 NO_ENCONTRADO`.

### `GET /api/plataforma/resumen`

```json
{
  "gimnasiosActivos": 3,
  "sociosConAcceso": 120,
  "ingresoMensualEsperado": [{ "moneda": "NIO", "total": 111.00 }, { "moneda": "USD", "total": 13.50 }],
  "cobrosPorVencer": 1,
  "cobrosVencidos": 0,
  "suspendidosPorPago": 1,
  "porDarDeBaja": 0
}
```

Nunca se suman monedas distintas. El ingreso cuenta los gimnasios activos con cobro, no los que están en prueba. `cobrosPorVencer` sí incluye las pruebas que terminan.

### `GET /api/plataforma/gimnasios`

Lo que ya traía cada gimnasio, más `suspendidoManual`, `suscripcion`, `plan` (el nombre, o `null`), `planId`, `numero` (el de cliente, desde 1001) y `administradores` (los activos). `activo` sigue hablando solo de la suspensión manual.

```json
{
  "id": "…", "nombre": "Gimnasio Ejemplo", "slug": "gimnasio-ejemplo", "moneda": "NIO", "activo": true,
  "fechaAlta": "2027-01-10T15:00:00Z", "sucursales": 2, "sociosRegistrados": 80, "sociosConAccesoHoy": 60,
  "ultimaActividad": "2027-03-10T14:20:00Z",
  "suspendidoManual": false,
  "suscripcion": {
    "estado": "POR_VENCER", "enPrueba": false, "proximoCobro": "2027-03-15", "diasRestantes": 5,
    "total": 13.50, "monedaCobro": "USD", "porDarDeBaja": false
  },
  "plan": "Plan de ejemplo", "planId": "…", "numero": 1001,
  "administradores": [{ "id": "…", "nombre": "Ana Prueba", "correo": "admin@ejemplo.test" }]
}
```

`proximoCobro` y `diasRestantes` van en `null` si es `SIN_COBRO`. `diasRestantes` es negativo si ya venció. `enPrueba` sigue en `true` cuando una prueba pasa a `POR_VENCER`, `VENCIDO` o `SUSPENDIDO_POR_PAGO`.

### `GET /api/plataforma/gimnasios/{id}`

Los campos de la lista, con `suscripcion` completa y sin `planId` ni `administradores`, más:

```json
{
  "correo": "contacto@gimnasio-ejemplo.test", "telefono": "0000-0000",
  "sociosNuevosPorMes": [{ "mes": "2026-04", "cantidad": 0 }, { "mes": "2027-03", "cantidad": 7 }],
  "suscripcion": {
    "estado": "POR_VENCER", "enPrueba": false, "proximoCobro": "2027-03-15", "diasRestantes": 5,
    "total": 13.50, "monedaCobro": "USD", "porDarDeBaja": false,
    "modalidad": "COBRO", "precioBase": 10.00, "extras": [{ "nombre": "Sucursal extra", "monto": 5.00 }],
    "seSuspendeEl": "2027-03-19", "suspendidoDesde": null,
    "subtotal": 15.00,
    "descuento": { "promocionId": "…", "nombre": "Apertura", "tipo": "PORCENTAJE", "valor": 10.00, "monto": 1.50, "hasta": "2027-06-15" }
  },
  "plan": {
    "id": "…", "nombre": "Plan de ejemplo",
    "sucursales": { "usados": 2, "maximo": 3, "adicionales": 1 },
    "personal": { "usados": 4, "maximo": 5, "adicionales": 0 },
    "socios": { "usados": 60, "maximo": null, "adicionales": 0 },
    "modulos": ["TIENDA", "RUTINAS"], "modulosAdicionales": ["RUTINAS"]
  },
  "pagos": [{
    "id": "…", "fecha": "2027-02-14", "monto": 13.50, "moneda": "USD", "metodo": "Transferencia", "meses": 1, "nota": null,
    "registradoPor": "plataforma@ejemplo.test", "registradoEn": "2027-02-14T16:00:00Z",
    "anulado": false, "anuladoPor": null, "anuladoEn": null, "anuladoMotivo": null,
    "reembolsos": [{
      "id": "…", "fecha": "2027-02-20", "monto": 5.00, "metodo": "Efectivo", "motivo": "…", "meses": 0,
      "registradoPor": "plataforma@ejemplo.test", "registradoEn": "2027-02-20T16:00:00Z",
      "anulado": false, "anuladoPor": null, "anuladoEn": null, "anuladoMotivo": null
    }]
  }],
  "historial": [{ "tipo": "PAGO_REGISTRADO", "autor": "plataforma@ejemplo.test", "fecha": "2027-02-14T16:00:00Z", "detalle": "…" }]
}
```

- `sociosNuevosPorMes` trae siempre 12 meses, del más viejo al actual, con ceros.
- `pagos` e `historial` van del más nuevo al más viejo. El historial trae como mucho 200 eventos guardados.
- `descuento` es `null` si no tiene o ya terminó; `promocionId` es `null` si es especial. `total` es `subtotal` menos `descuento.monto`.
- `plan`: `maximo` ya suma lo adicional y `null` es sin límite. Sin plan asignado, `id` y `nombre` van en `null`.
- `autor` es `null` en lo que pasó solo, al cumplirse la fecha. `detalle` puede ser `null`.
- Tipos: `GIMNASIO_REGISTRADO`, `PRECIO_CAMBIADO`, `PLAN_CAMBIADO`, `VIGENCIA_CAMBIADA`, `DIAS_AGREGADOS`, `PAGO_REGISTRADO`, `PAGO_ANULADO`, `REEMBOLSO_REGISTRADO`, `REEMBOLSO_ANULADO`, `DESCUENTO_APLICADO`, `DESCUENTO_QUITADO`, `SUSPENDIDO_MANUAL`, `REACTIVADO_MANUAL`, `SUSPENDIDO_POR_PAGO`, `REACTIVADO_POR_PAGO`, `ENLACE_GENERADO`.
- Los administradores siguen en `GET /api/plataforma/gimnasios/{id}/administradores`.

### Cambios

`Detalle` es el objeto `suscripcion` del detalle, completo.

| Ruta (tras `/api/plataforma/gimnasios/{id}/suscripcion`) | Cuerpo | Respuesta |
| --- | --- | --- |
| `PUT /precio` | `{"precioBase": 10.00, "monedaCobro": "USD", "extras": [{"nombre": "Sucursal extra", "monto": 3.50}]}` | `200` Detalle |
| `PUT /vigencia` | `{"modalidad": "COBRO", "venceEl": "2027-04-15", "confirmarSuspension": false}` | `200` Detalle |
| `POST /dias` | `{"clave": "<uuid>", "dias": 5, "nota": "Cortesía"}` | `200` Detalle |
| `POST /pagos` | `{"clave": "<uuid>", "fecha": "2027-03-10", "monto": 13.50, "metodo": "Transferencia", "meses": 1, "nota": null}` | `201`, o `200` si se repite: `{"pago": …, "suscripcion": Detalle}` |
| `POST /pagos/{pagoId}/anular` | `{"motivo": "Se registró dos veces", "confirmarSuspension": false}` | `200` `{"pago": …, "suscripcion": Detalle}` |
| `POST /pagos/{pagoId}/reembolsos` | `{"clave": "<uuid>", "fecha": "2027-03-10", "monto": 5.00, "metodo": "Efectivo", "motivo": "…", "meses": 0, "confirmarSuspension": false}` | `200` `{"pago": …, "suscripcion": Detalle}` |
| `POST /pagos/{pagoId}/reembolsos/{reembolsoId}/anular` | `{"motivo": "Se anotó mal"}` | `200` `{"pago": …, "suscripcion": Detalle}` |
| `PUT /descuento` | `{"promocionId": "…"}`, o `{"nombre": "Fundador", "tipo": "MONTO", "valor": 5.00, "meses": null}` | `200` Detalle |
| `DELETE /descuento` | | `200` Detalle |

- **Precio:** reemplaza todo, así que los extras que no vengan se quitan. Hasta 20. `monedaCobro` es `NIO` o `USD`.
- **Vigencia:** `modalidad` es `SIN_COBRO` (sin `venceEl`), `PRUEBA` o `COBRO` (con `venceEl`, entre un año atrás y cinco adelante). Sirve para empezar a cobrar, dejar de cobrar y corregir la fecha. Repetir la última vigencia fijada no anota nada.
- **Días:** de 1 a 365. En un gimnasio sin cobro da `409`.
- **Pago:** `metodo` es `Efectivo`, `Transferencia`, `Tarjeta` u `Otro`; de 1 a 24 meses; la fecha no puede ser futura ni de hace más de un año. La moneda es la de cobro del gimnasio en ese momento. El monto se escribe a mano y no se compara con el precio.
- **`clave`:** un UUID que la web genera al abrir el formulario y repite si reintenta. La misma clave devuelve lo ya guardado; con otros datos da `409 CONFLICTO`.
- **Anular** un pago ya anulado devuelve lo mismo y no anota nada.

La suspensión manual, la moneda, el alta y los enlaces de acceso siguen en sus rutas. Generar un enlace para un gimnasio suspendido por pago da `409`: no serviría.

### Planes de la plataforma

| Ruta | Cuerpo | Respuesta |
| --- | --- | --- |
| `GET /api/plataforma/planes` | | `200` lista |
| `POST /api/plataforma/planes` | El plan | `201` |
| `PUT /api/plataforma/planes/{id}` | El plan, con `aplicarPrecio` opcional | `200` |
| `DELETE /api/plataforma/planes/{id}` | | `204`; `409` si algún gimnasio lo tiene |
| `PUT /api/plataforma/gimnasios/{id}/suscripcion/plan` | `{"planId": "…", "sucursalesAdicionales": 1, "personalAdicional": 0, "sociosAdicionales": 0, "modulosAdicionales": [], "usarPrecioDelPlan": false}` | `200` |

```json
{
  "nombre": "Plan de ejemplo", "descripcion": null, "precio": 1.00, "moneda": "USD",
  "maxSucursales": 2, "maxPersonal": 5, "maxSocios": null, "modulos": ["TIENDA"], "activo": true, "publico": false
}
```

La lista agrega `id` y `gimnasios`, cuántos lo tienen. `planId: null` deja al gimnasio sin plan. El alta (`POST /api/plataforma/gimnasios`) acepta `planId` y pone su precio.

Pasarse de un límite da `409 LIMITE_DEL_PLAN`; cambiar algo que el plan no trae, `403 FUERA_DEL_PLAN`.

### Promociones

`GET` y `POST /api/plataforma/promociones`; `PUT` y `DELETE /api/plataforma/promociones/{id}`.

```json
{
  "nombre": "Apertura", "tipo": "PORCENTAJE", "valor": 10.00, "moneda": null, "meses": 3, "planId": null,
  "empiezaEl": null, "terminaEl": "2027-12-31", "publica": true, "activa": true
}
```

`tipo` es `PORCENTAJE` (hasta 100, sin `moneda`) o `MONTO` (con `moneda`). `meses` va de 1 a 36; `null` es sin fin. La lista agrega `id`, `plan` (el nombre) y `gimnasios`, cuántos la tienen hoy. Eliminar un plan elimina las promociones que eran solo para él.

### Página principal

- `GET /api/producto`, sin sesión: `{"contacto": {"correo": …, "whatsapp": …}, "planes": […], "politicaReembolso": {"texto": …, "cambiadaEl": …}}`. Se guarda un minuto en el navegador. No dice cuántos clientes hay.
- `GET` y `PUT /api/plataforma/producto`: `{"correo": null, "whatsapp": "50500000000", "politicaReembolso": "…", "politicaPublicada": false}`.

El texto de la política no admite HTML: una línea en blanco separa párrafos, `# ` abre un subtítulo y `- ` un punto.

### El plan desde el gimnasio

- `GET /api/suscripcion/plan`, solo `ROLE_ADMIN`: `{"plan": …, "estado": "AL_DIA", "enPrueba": false, "venceEl": "2027-03-15", "diasRestantes": 12}`, con el mismo `plan` del detalle. Sin montos.
- `GET /api/suscripcion/modulos`, cualquier sesión del gimnasio: `{"modulos": ["TIENDA", "RUTINAS"]}`.

### `GET /api/suscripcion/aviso`

Solo `ROLE_ADMIN`, sobre su propio gimnasio. Siempre `200`, sin montos.

```json
{ "avisar": true, "estado": "POR_VENCER", "enPrueba": false, "venceEl": "2027-03-15", "diasRestantes": 5, "seSuspendeEl": "2027-03-19" }
```

Con `avisar: false` lo demás va en `null`. Avisa desde 7 días antes y durante el margen.

## Decisiones

1. La prueba usa el mismo calendario que un pago: avisa a los 7 días y tiene 3 de margen.
2. Registrar un pago en un gimnasio sin cobro empieza a cobrarle.
3. El precio 0 es válido, pero no evita la suspensión: para no cobrar está `SIN_COBRO`.
4. Los 30 días para `porDarDeBaja` cuentan los días que de verdad estuvo suspendido. Fijar hoy una fecha de hace dos meses no lo marca en el acto.
5. La suspensión por pago ocurre sola. Mientras dura, el historial la muestra calculada; queda guardada cuando termina.
6. Las suspensiones manuales anteriores a este cambio no se anotaban, así que no aparecen.
7. El historial dice quién generó un enlace y cuándo, no para quién ni cuál era.
8. Las tareas diarias (vencimientos, avisos) se saltan los gimnasios suspendidos por pago, como ya hacían con los manuales.
9. Con las dos suspensiones a la vez manda la manual: el dueño no ve el mensaje de renovar, porque pagar no lo arreglaría.
10. Todos los gimnasios comparten la zona de `APP_ZONA_HORARIA`; no hay una por gimnasio.
11. Si al reactivarse por pago sigue la suspensión manual, el evento `REACTIVADO_POR_PAGO` dice «Sigue suspendido por la plataforma».
12. Un celular que no vuelve a conectarse no puede enterarse de la suspensión: ahí se puede seguir entrenando sin conexión con lo guardado. Se acepta.

## Base de datos (V29)

`suscripciones`, `suscripcion_extras`, `suscripcion_pagos`, `suscripcion_movimientos` y `plataforma_eventos`. La migración no crea ninguna fila. La V28 (moneda guardada) **tiene que estar aplicada antes**; ya está en `main`.

## Base de datos (V37)

`planes_plataforma`, `asistencia_reingresos` y las columnas del plan en `suscripciones`. No asigna plan a nadie. La V36 es de #106 y **debe desplegarse antes**: si la V37 llega primero, Flyway rechaza la V36 por ir fuera de orden y habrá que renumerarla.

## Base de datos (V38)

`promociones_plataforma`, `suscripcion_reembolsos`, `producto_ajustes` (una sola fila), el descuento en `suscripciones`, `planes_plataforma.publico` y `gimnasios.numero`. Numera a los gimnasios que ya existen por fecha de alta, desde 1001. No publica planes ni cambia precios.
