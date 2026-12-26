<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/marca/saasgym-horizontal-fondo-oscuro.svg">
    <img src="docs/marca/saasgym-horizontal-fondo-claro.svg" alt="SaasGym" width="290">
  </picture>
</p>

<h1 align="center">Sistema para administrar gimnasios</h1>

<p align="center">
  Una web para el dueño y la recepción, una app Android para socios y entrenadores, y una API que las une.
</p>

<p align="center">
  <a href="https://github.com/JORGECUBILLO24/SaasGym/actions/workflows/ci.yml"><img src="https://github.com/JORGECUBILLO24/SaasGym/actions/workflows/ci.yml/badge.svg?branch=main" alt="Pruebas automáticas de main"></a>
</p>

<p align="center">
  <a href="#qué-hace">Qué hace</a> ·
  <a href="#cómo-está-hecho">Cómo está hecho</a> ·
  <a href="#correrlo-en-local">Correrlo en local</a> ·
  <a href="#configuración">Configuración</a> ·
  <a href="#documentación">Documentación</a>
</p>

<p align="center">
  <picture>
    <source media="(prefers-reduced-motion: reduce)" srcset="docs/capturas/readme/portada-fija.webp">
    <img src="docs/capturas/readme/portada.webp" alt="Portada de SaasGym: «El peso lo carga el sistema. Tú atiendes a tu gente.» Alrededor de una mancuerna en 3D pasan el carné del socio, las monedas de un cobro, el código QR de la entrada, un producto y un cronómetro." width="100%">
  </picture>
</p>

Muchos gimnasios pequeños llevan socios, cobros y vencimientos en un cuaderno. SaasGym junta en un solo lugar quién puede entrar, quién debe, qué falta en la tienda y qué le toca entrenar a cada socio.

Varios gimnasios usan la misma instalación. Cada uno tiene su nombre, su logo y sus colores, y ve solo lo suyo.

## Qué hace

Las capturas usan gimnasios, personas y montos inventados.

### Para el dueño y la recepción: la web

![Inicio del panel: pendientes del día, membresías por vencer y productos por reponer](docs/capturas/readme/panel-inicio.webp)

- **Socios.** Cada uno con su plan, sus pagos y sus entradas. Se pueden pasar todos desde un Excel: antes de guardar se ve qué filas tienen problemas, y se puede deshacer durante 24 horas. Si alguien se lesiona o viaja, su membresía se congela y esos días se le suman al vencimiento.
- **Cobros.** Efectivo, tarjeta o transferencia, con factura y el nombre de quien cobró. Un cobro se anula con su motivo, no se borra. El cierre de caja dice cuánto efectivo debería haber y lo compara con el contado.
- **Entrada.** Recepción muestra un código QR que vence y sirve una sola vez; el socio lo escanea con la app. Salir y volver el mismo día cuenta como una sola asistencia. Con una pantalla en la entrada y un relé, ese mismo escaneo abre un torniquete o una puerta.
- **Seguimiento.** A quién escribirle hoy: quién está por vencer, quién venció y quién dejó de venir, con el mensaje de WhatsApp ya escrito.
- **Clases.** Horario semanal con cupo. El socio aparta su lugar desde la app.
- **Tienda.** Existencias por sucursal, ventas en mostrador y pedidos que se hacen en la app y se retiran en recepción. Un batido descuenta sus ingredientes.
- **Finanzas.** Ingresos, gastos y balance por sucursal, con reportes en PDF y Excel.
- **Personal.** Puestos con los permisos que el dueño elija y un historial de quién cambió qué.
- **Página propia.** Planes, horario, sucursales y contacto del gimnasio. El dueño la edita desde el panel.

| Cierre de caja | Clases |
| --- | --- |
| ![Lo que entró por efectivo, tarjeta y transferencia, junto al conteo del efectivo](docs/capturas/readme/panel-caja.webp) | ![Clases de los próximos siete días con los lugares que quedan](docs/capturas/readme/panel-clases.webp) |

| Finanzas | Página propia del gimnasio |
| --- | --- |
| ![Balance, ingresos y gastos por categoría](docs/capturas/readme/panel-finanzas.webp) | ![Página pública del Gimnasio Demo con su nombre, sus colores y sus planes](docs/capturas/readme/pagina-gimnasio.webp) |

### Para socios y entrenadores: la app Android

![Cuatro pantallas de la app: el inicio con el plan de hoy, el registro de series con descanso, las clases con su cupo y la cámara leyendo el QR del gimnasio para entrar](docs/capturas/readme/app.webp)

- **Entrar.** El socio toca QR y escanea con la cámara el código que muestra el gimnasio. Queda registrada su asistencia y, si hay puerta, se abre.
- **Entrenar sin señal.** La rutina por días, con la animación de cada ejercicio. Cada serie se guarda en el teléfono y sube sola cuando vuelve la conexión.
- **Su cuenta.** Plan y vencimiento, pagos, clases, pedidos de la tienda y avisos en la barra del celular.
- **Progreso.** Peso, avance por semana y rachas de asistencia con premios que pone el gimnasio.
- **Comidas y objetivo.** Calorías aproximadas de un plato a partir de su foto y de las cantidades que confirma el socio, y una meta según su peso y sus medidas. Cada membresía incluye o no Comidas y la foto del estado físico.
- **Entrenador.** Arma rutinas, sigue la asistencia de sus socios, chatea con ellos y vende productos de la tienda.

### Para quien vende SaasGym: la plataforma

![Panel de plataforma: gimnasios con su suscripción, próximo cobro y los que necesitan atención](docs/capturas/readme/plataforma.webp)

- **Planes.** Precio, límites de sucursales, personal y socios, y qué partes de la web incluye cada uno. A un cliente se le pueden dar extras u otro precio.
- **Suscripciones.** Prueba, próximo cobro, promociones y reembolsos. Un gimnasio se suspende y se reactiva sin perder sus datos.
- **Sistema.** Fallos del servidor, correos y último respaldo en una pantalla. La cuenta se puede proteger con un código al entrar.

### Lo que hay que encender

El código ya está, pero cada una de estas funciones depende de una cuenta, un equipo o una decisión:

| Función | Qué necesita | Guía |
| --- | --- | --- |
| Correos: códigos, avisos y contraseña olvidada | Una cuenta en Brevo o Resend | [Operación](docs/OPERACION.md#correo) |
| Respaldo diario, cifrado y comprobado | Un almacén privado y sus claves | [Operación](docs/OPERACION.md#respaldos-automáticos) |
| Torniquetes y puertas | Una computadora con su pantalla y un relé | [Puertas](docs/PUERTAS.md) |
| Factura fiscal | Que un contador revise los datos y la numeración | [Facturación](docs/FACTURACION.md) |
| App con la marca de un gimnasio | Su ícono, su llave de firma y su cuenta en la tienda | [App con marca](docs/APP_CON_MARCA.md) |
| Entrar con Google y fotos con IA | Una cuenta en cada servicio | [Configuración](#configuración) |

El pago en línea que se confirma solo todavía no existe: cada gimnasio pone el enlace de pago de su banco y recepción confirma. El resto de lo pendiente está en el [estado del proyecto](docs/ESTADO.md).

## Cómo está hecho

| Parte | Carpeta | Con qué |
| --- | --- | --- |
| API | [`SpartanGymAPI`](SpartanGymAPI) | Java, Spring Boot 4, Spring Security, Hibernate, Flyway, PostgreSQL |
| Web | [`SpartanGymWeb`](SpartanGymWeb) | React 19, Vite, Tailwind CSS, Three.js, Vitest |
| App | [`SpartanGymApp`](SpartanGymApp) | Kotlin, Jetpack Compose, Room, WorkManager, Retrofit, CameraX |
| Puerta | [`scripts/puerta`](scripts/puerta) | Python, sin dependencias |

Las carpetas conservan el nombre con que empezó el proyecto.

```mermaid
flowchart LR
  web["Web (React)<br>dueño, recepción y plataforma"] --> api["API<br>(Spring Boot)"]
  app["App Android (Compose)<br>socios y entrenadores"] --> api
  app <--> local[("Room<br>datos en el teléfono")]
  puerta["Programa de la puerta<br>pantalla y relé"] --> api
  otros["Otros sistemas<br>solo leen"] --> api
  api --> pg[("PostgreSQL<br>datos por gimnasio")]
  api -.-> correo["Correo<br>Brevo, Resend o SMTP"]
  api -.-> ia["IA y tabla de calorías"]
  api -.-> redis[("Redis<br>QR con varias réplicas")]
```

Las líneas punteadas son opcionales. El detalle está en [Arquitectura](docs/ARCHITECTURE.md).

**Decisiones que vale la pena conocer**

- **Datos separados por gimnasio.** Todos comparten una base y cada fila lleva su gimnasio. Hibernate agrega ese filtro con `@TenantId`, así que no depende de que alguien se acuerde de escribirlo. Hay pruebas que intentan leer y cambiar datos de otro gimnasio.
- **La app sin señal.** Cada serie se guarda primero en el teléfono, con un identificador creado ahí mismo. Si el envío se repite, no se duplica.
- **Cobros que no se repiten.** La web y la app mandan una `Idempotency-Key`, que se guarda en la misma transacción que el cobro. Un reintento recibe la respuesta de la primera vez.
- **La base solo cambia con migraciones.** Flyway las aplica al arrancar la API. Una que ya se aplicó no se edita: se agrega otra. Las reglas están en [Migraciones](docs/MIGRACIONES.md).

## Correrlo en local

Hace falta Git, JDK 21, Node.js 22.13 o superior y Docker. Si ya tienes PostgreSQL, en vez de Docker basta una base vacía llamada `saasgym_db`.

### 1. Base de datos y API

Cambia `elige-una` por una contraseña tuya: con ese mismo valor se crea la base y se conecta la API. Si ya tienes PostgreSQL, salta el `docker run` y pon tu usuario y tu contraseña.

**Windows (PowerShell)**

```powershell
git clone https://github.com/JORGECUBILLO24/SaasGym.git
cd SaasGym

$env:SPRING_PROFILES_ACTIVE = "local"
$env:SPRING_DATASOURCE_URL = "jdbc:postgresql://localhost:5432/saasgym_db"
$env:SPRING_DATASOURCE_USERNAME = "postgres"
$env:SPRING_DATASOURCE_PASSWORD = "elige-una"

docker run -d --name saasgym-db -p 5432:5432 -e POSTGRES_DB=saasgym_db -e POSTGRES_PASSWORD="$env:SPRING_DATASOURCE_PASSWORD" postgres:16

cd SpartanGymAPI
.\mvnw.cmd spring-boot:run
```

**Mac, Linux o Git Bash**

```bash
git clone https://github.com/JORGECUBILLO24/SaasGym.git
cd SaasGym

export SPRING_PROFILES_ACTIVE=local
export SPRING_DATASOURCE_URL=jdbc:postgresql://localhost:5432/saasgym_db
export SPRING_DATASOURCE_USERNAME=postgres
export SPRING_DATASOURCE_PASSWORD='elige-una'

docker run -d --name saasgym-db -p 5432:5432 -e POSTGRES_DB=saasgym_db -e POSTGRES_PASSWORD="$SPRING_DATASOURCE_PASSWORD" postgres:16

cd SpartanGymAPI
./mvnw spring-boot:run
```

La API crea las tablas al arrancar. Está lista cuando <http://localhost:8080/api/salud> responde `{"estado":"ok"}`. Otro día, la base se enciende con `docker start saasgym-db`.

Sin `SPRING_PROFILES_ACTIVE=local` la API se comporta como en un servidor y no arranca sin secretos propios.

### 2. Web

En otra terminal, desde la carpeta del repositorio:

```bash
cd SpartanGymWeb
npm ci
npm run dev
```

Queda en <http://localhost:5173>. No necesita `.env`: en desarrollo reenvía `/api` a `http://localhost:8080`.

### 3. Datos para probar

La base nueva no trae cuentas. Cuando la API haya arrancado una vez, el [comando de datos de demostración](docs/datos-demo.md#cómo-se-ejecuta) crea «Gimnasio Demo» con socios, pagos, ventas y rutinas inventados.

Después entra en <http://localhost:5173/login?gimnasio=gimnasio-demo> con `admin@demo.saasgym.test` y la contraseña que le pusiste. La cuenta de la plataforma [se crea aparte](docs/DEVELOPMENT.md#la-cuenta-de-plataforma).

### 4. App Android

Abre `SpartanGymApp` en Android Studio, con el SDK 36.1 instalado, y ejecútala en un emulador. Ya apunta a la API de tu computadora (`http://10.0.2.2:8080/`). Desde la terminal:

```bash
cd SpartanGymApp
./gradlew assembleDebug        # en Windows: .\gradlew.bat assembleDebug
```

El APK queda en `app/build/outputs/apk/debug/app-debug.apk`.

<details>
<summary>Usarla en un teléfono de verdad</summary>

1. El teléfono y la computadora tienen que estar en la misma red.
2. Compila con la dirección de tu computadora:

   ```bash
   ./gradlew assembleDebug "-PSAASGYM_API_BASE_URL_DEBUG=http://IP_DE_TU_COMPUTADORA:8080/"
   ```

3. Abre `http://IP_DE_TU_COMPUTADORA:8080/api/salud` en el navegador del teléfono. Si no responde, revisa el firewall.
4. Para probar la entrada, abre **Entrada QR** en el panel y escanea el código con el botón del QR, en el centro de la barra de la app, con un socio que tenga la membresía activa.

Si Gradle no encuentra el SDK, crea `SpartanGymApp/local.properties` con su ruta, por ejemplo `sdk.dir=C:\\Users\\TU_USUARIO\\AppData\\Local\\Android\\Sdk`.

</details>

## Pruebas

| Parte | Carpeta | Comandos |
| --- | --- | --- |
| API | `SpartanGymAPI` | `./mvnw test` |
| Web | `SpartanGymWeb` | `npm run lint`, `npm run typecheck`, `npm test` y `npm run build` |
| App | `SpartanGymApp` | `./gradlew testDebugUnitTest` |
| Puerta | `scripts/puerta` | `python3 -m unittest probar_puerta` |

En Windows se usa `.\mvnw.cmd`, `.\gradlew.bat` y `py`.

Las pruebas de la API que usan PostgreSQL y Redis reales se saltan si no defines `SAASGYM_IT_DB_URL`, `SAASGYM_IT_DB_USER`, `SAASGYM_IT_DB_PASSWORD` y `SAASGYM_IT_REDIS_URL`. Usa una base aparte, solo para pruebas.

En cada PR, [GitHub Actions](.github/workflows/ci.yml) corre las de la API, la web y la app, según lo que haya cambiado. Las de la puerta se corren a mano.

## Configuración

Todo se configura con variables de entorno, en el servidor y nunca en Git. [`render.yaml`](render.yaml) define el servicio de la API.

<details>
<summary><b>API: lo que necesita un servidor</b></summary>

| Variable | Para qué |
| --- | --- |
| `SPRING_PROFILES_ACTIVE` | `default`. El perfil `local` es solo para desarrollo |
| `SPRING_DATASOURCE_URL` | PostgreSQL en formato JDBC: `jdbc:postgresql://…` |
| `SPRING_DATASOURCE_USERNAME` y `SPRING_DATASOURCE_PASSWORD` | Usuario y contraseña de la base |
| `JWT_SECRET` | Firma las sesiones. En Base64 |
| `ATTENDANCE_QR_SECRET` | Firma los códigos QR |
| `APP_CORS_ORIGINS` | Direcciones de la web que pueden llamar a la API, separadas por coma |
| `APP_WEB_RESET_PASSWORD_URL` | Página para restablecer la contraseña, con `https` |
| `PLATAFORMA_ADMIN_EMAIL` | Correo de la cuenta de la plataforma. Uno que no use ninguna otra cuenta |

Crea un valor distinto para `JWT_SECRET` y para `ATTENDANCE_QR_SECRET` con `openssl rand -base64 48` (en Windows, desde Git Bash) y úsalo completo. Si falta uno, la API no arranca y el log dice cuál.

</details>

<details>
<summary><b>API: correo</b></summary>

| Variable | Para qué |
| --- | --- |
| `MAIL_PROVIDER` | `brevo`, `resend` o `smtp` (el valor por defecto). Render no deja salir por SMTP |
| `MAIL_API_KEY` | Clave de Brevo o de Resend |
| `MAIL_FROM` | Remitente, verificado en el proveedor |
| `MAIL_HOST`, `MAIL_USERNAME` y `MAIL_PASSWORD` | Solo con `smtp`. El puerto es el 587, con TLS |
| `APP_VERIFICAR_CORREO` | `true`: quien crea su cuenta confirma el correo con un código. `false` mientras no haya proveedor |

</details>

<details>
<summary><b>API: opcionales</b></summary>

| Variable | Para qué | Si no se pone |
| --- | --- | --- |
| `APP_ZONA_HORARIA` | Fechas de membresías y vencimientos | `America/Managua` |
| `IA_API_KEY`, `IA_API_URL` e `IA_MODELO` | Leer fotos de comidas y del estado físico. Sirve cualquier API compatible con la de OpenAI | Sin Comidas; el objetivo usa solo fórmulas |
| `IA_LIMITE_COMIDAS_DIA` e `IA_LIMITE_EVALUACIONES_DIA` | Fotos por socio y por día | 15 y 5 |
| `USDA_API_KEY` y `USDA_API_URL` | Tabla de calorías de los alimentos | Clave de prueba, con límite bajo |
| `GOOGLE_CLIENT_ID` y `GOOGLE_ACCOUNT_LINKS` | Entrar con Google | Apagado |
| `APP_QR_SESSION_STORE` y `SPRING_DATA_REDIS_URL` | `redis` cuando hay más de una réplica de la API | `memory` |
| `SPRING_DATA_REDIS_CONNECT_TIMEOUT` y `SPRING_DATA_REDIS_TIMEOUT` | Espera máxima a Redis | `2s` |
| `JWT_EXPIRATION` | Duración de la sesión, en milisegundos | 24 horas |
| `PASSWORD_RESET_EXPIRATION_MINUTES` | Vigencia del enlace de contraseña olvidada | 30 minutos |
| `PLATAFORMA_ENLACE_ACCESO_HORAS` | Vigencia del enlace que recibe un administrador nuevo | 24 horas |
| `APP_PEDIDOS_EXPIRACION_HORAS` | Tiempo que un pedido aparta el producto | 24 horas |
| `APP_PEDIDOS_MAX_PENDIENTES` y `APP_PEDIDOS_MAX_UNIDADES` | Pedidos sin pagar por socio y unidades por producto | 3 y 20 |
| `APP_PEDIDOS_REVISION_MS` | Cada cuánto se cancelan los pedidos vencidos, en milisegundos | 5 minutos |
| `APP_RATE_LIMIT_ENABLED` | Límite de intentos al entrar y registrarse | `true` |
| `APP_AUTH_COOKIE_SECURE` | `false` solo para probar la web desde otra computadora por `http` | `true` |
| `PORT` | Puerto de la API | `8080` |
| `FLYWAY_ENABLED`, `JPA_SHOW_SQL` y `LOG_LEVEL_APP` | Migraciones al arrancar, SQL en el log y nivel del log | `true`, `false` e `INFO` |

</details>

<details>
<summary><b>Web y app</b></summary>

Lo que empieza con `VITE_` queda a la vista en el navegador: ahí no va ninguna clave.

| Variable de la web | Para qué | Si no se pone |
| --- | --- | --- |
| `VITE_API_BASE_URL` | Dirección de la API | `/api`, en el mismo dominio |
| `VITE_API_DIRECTA_URL` | API a la que se llama para despertarla si el servidor se duerme | No se despierta nada |
| `VITE_API_PROXY` | A dónde se reenvía `/api` en desarrollo | `http://localhost:8080` |
| `VITE_GOOGLE_CLIENT_ID` | Muestra el botón de Google | Sin botón |
| `VITE_DEFAULT_GYM_SLUG` | Gimnasio que se abre si la dirección no dice cuál | `spartan-gym` |

| Propiedad de la app (`-P…`) | Para qué | Si no se pone |
| --- | --- | --- |
| `SAASGYM_API_BASE_URL_DEBUG` | API de la versión de pruebas | `http://10.0.2.2:8080/` |
| `SAASGYM_API_BASE_URL_RELEASE` | API de la versión que se reparte | La de producción |
| `SAASGYM_GOOGLE_WEB_CLIENT_ID` | Muestra el botón de Google | Sin botón |
| `SAASGYM_MARCA` | Carpeta con el nombre, el ícono y el color de un gimnasio | La marca SaasGym |

</details>

<details>
<summary><b>Entrar con Google</b></summary>

1. En Google Cloud, crea un [cliente OAuth de tipo aplicación web](https://developers.google.com/identity/gsi/web/guides/get-google-api-clientid) y autoriza la dirección de la web. En desarrollo son dos: `http://localhost` y `http://localhost:5173`.
2. Pon su ID en `GOOGLE_CLIENT_ID` (API), en `VITE_GOOGLE_CLIENT_ID` (web) y en `SAASGYM_GOOGLE_WEB_CLIENT_ID` (app). El ID es público y no hace falta el secreto de OAuth.
3. Para la app, crea también en ese proyecto un [cliente de tipo Android](https://codelabs.developers.google.com/sign-in-with-google-android) con el paquete `com.saasgym.app` y la huella SHA-1 de la llave con que se firma.

Entra quien tenga en Google el mismo correo, verificado, que en su cuenta del gimnasio. Desde Google no se crean cuentas. Si el correo no coincide, se vincula a mano con `GOOGLE_ACCOUNT_LINKS=sub=correo,…`, donde `sub` es el identificador que da Google.

Falta probarlo con una cuenta de verdad.

</details>

Para publicar una versión, los pasos están en [Estado del proyecto](docs/ESTADO.md#publicar).

## Documentación

| Para | Documento |
| --- | --- |
| Saber qué está en producción y qué falta | [Estado del proyecto](docs/ESTADO.md) |
| Desarrollar | [Guía de desarrollo](docs/DEVELOPMENT.md), [arquitectura](docs/ARCHITECTURE.md), [migraciones](docs/MIGRACIONES.md) y [datos de demostración](docs/datos-demo.md) |
| Operar el servicio | [Respaldos, correo y avisos](docs/OPERACION.md) |
| Conectar equipos y sistemas | [Torniquetes y puertas](docs/PUERTAS.md) y [otros sistemas](docs/INTEGRACIONES.md) |
| Vender a un gimnasio | [Factura fiscal](docs/FACTURACION.md) y [app con su marca](docs/APP_CON_MARCA.md) |
| Conocer el origen de las animaciones | [Licencia de las animaciones](docs/ANIMACIONES.md) |

En [`docs`](docs) quedan también los planes y las revisiones anteriores.

## Cómo se trabaja

Nadie hace push a `main`: cada cambio va en una rama y un PR, con sus pruebas en verde. Los commits van en español, como `fix(web): …` o `docs: …`. Las demás reglas están en [AGENTS.md](AGENTS.md) y lo pendiente, en los [issues](https://github.com/JORGECUBILLO24/SaasGym/issues).

## Equipo

| Persona | En qué trabajó |
| --- | --- |
| Gabriel García ([THEGABOALE](https://github.com/THEGABOALE)) | Base de la API, seguridad, pagos y membresías, migraciones, suscripciones y panel de plataforma, entrenamiento sin señal, despliegue |
| Jorge Cubillo ([JORGECUBILLO24](https://github.com/JORGECUBILLO24)) | Panel web, diseño de la app, horario y rachas, tienda con pedidos, biblioteca de ejercicios, cuentas y contraseñas, portada en 3D, planes de la plataforma, caja, clases, permisos y puertas |
| Julio ([jcsalamanca-uam](https://github.com/jcsalamanca-uam)) | Pruebas de calidad, validaciones y seguridad, avisos de vencimiento, mensajes entre socio y entrenador, sucursal principal, moneda por gimnasio |
| Nicolás | Primeras pantallas de la app |
