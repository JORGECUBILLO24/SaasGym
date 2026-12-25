<img src="docs/marca/saasgym-1024.png" alt="Logo de SaasGym" width="96">

# SaasGym

Sistema para administrar gimnasios: una **web** para el dueño y la recepción, una **app Android** para socios y entrenadores, y una **API** que las une. Varios gimnasios usan la misma instalación y cada uno ve solo lo suyo.

**El problema que resuelve:** muchos gimnasios pequeños llevan socios, cobros y vencimientos en un cuaderno. SaasGym junta en un solo lugar quién puede entrar, quién debe, qué falta en la tienda y qué le toca entrenar a cada socio.

![Portada de SaasGym](docs/capturas/readme/portada.webp)

| Panel del gimnasio | Finanzas |
| --- | --- |
| ![Inicio del panel con pendientes y membresías por vencer](docs/capturas/readme/panel-inicio.webp) | ![Balance, ingresos y gastos](docs/capturas/readme/panel-finanzas.webp) |

| Página pública de cada gimnasio | App: inicio | App: rutina |
| --- | --- | --- |
| ![Página pública del Gimnasio Demo](docs/capturas/readme/pagina-gimnasio.webp) | <img src="docs/capturas/readme/app-inicio.webp" alt="Inicio de la app del socio" width="220"> | <img src="docs/capturas/readme/app-rutina.webp" alt="Rutina del socio por días" width="220"> |

Las capturas usan «Gimnasio Demo», con personas y montos inventados.

## Qué hace

**Dueño y recepción (web)**

- Socios, planes, cobros, renovaciones y transferencias por validar.
- Entrada con código QR que vence y se usa una sola vez.
- Tienda con inventario por sucursal, ventas con factura y pedidos hechos desde la app.
- Finanzas y reportes en PDF y Excel.
- Personal con roles, varias sucursales, horario y días cerrados.
- Página pública del gimnasio, que el dueño edita desde el panel.

**Socios y entrenadores (app Android)**

- Rutina por días con animación de cada ejercicio, y registro de series y peso aunque no haya señal.
- Entrada con QR, estado del plan, tienda, chat entre socio y entrenador, progreso, comidas y rachas.
- El entrenador crea rutinas y sigue la asistencia de sus socios.

**Plataforma**

- Un panel aparte para dar de alta gimnasios, llevar su suscripción y suspenderlos o reactivarlos.

## Tecnologías

| Parte | Carpeta | Con qué está hecha |
| --- | --- | --- |
| API | `SpartanGymAPI` | Java, Spring Boot 4, Spring Security con JWT, Hibernate, Flyway, PostgreSQL, Redis opcional |
| Web | `SpartanGymWeb` | React 19, Vite, Tailwind CSS, Vitest |
| App | `SpartanGymApp` | Kotlin, Jetpack Compose, Room, WorkManager, Retrofit, CameraX |
| Integración | `.github/workflows` | GitHub Actions; la API lleva `Dockerfile` y `render.yaml` |

Las carpetas conservan el nombre con que empezó el proyecto.

## Arquitectura

```mermaid
flowchart LR
  web["Web (React)<br>dueño, recepción y plataforma"] -->|"HTTPS + JWT"| api["API (Spring Boot)"]
  app["App Android (Compose)<br>socios y entrenadores"] -->|"HTTPS + JWT"| api
  app <--> local[("Room<br>datos en el teléfono")]
  api --> pg[("PostgreSQL<br>datos por gimnasio")]
  api -.->|"opcional, varias réplicas"| redis[("Redis<br>sesiones del QR")]
  api -.-> correo["Correo SMTP"]
```

## Decisiones técnicas

- **Datos separados por gimnasio.** Todos comparten una base, y cada fila lleva su gimnasio. Hibernate agrega ese filtro a las consultas con `@TenantId`, así que no depende de que alguien se acuerde de escribirlo. Hay pruebas de integración que intentan leer y cambiar datos de otro gimnasio.
- **La app sin señal.** Cada serie se guarda primero en el teléfono (Room) y WorkManager la sube cuando vuelve la conexión. El identificador se crea en el teléfono, así que si un envío se repite no se duplica nada.
- **Migraciones.** La base cambia solo con archivos numerados de Flyway, que se aplican al arrancar la API. Un archivo ya aplicado no se edita: se agrega otro. El CI las corre todas sobre un PostgreSQL vacío. Reglas en [docs/MIGRACIONES.md](docs/MIGRACIONES.md).

## Correrlo en local

Necesitas Git, PostgreSQL, Java 21, Node.js 22.13 o superior y, para la app, Android Studio.

### 1. Base de datos

```powershell
git clone https://github.com/JORGECUBILLO24/SaasGym.git
cd SaasGym
```

Crea una base PostgreSQL vacía llamada `saasgym_db`. La API crea las tablas al arrancar.

### 2. API

Variables mínimas para desarrollo local. `SPRING_PROFILES_ACTIVE=local` es
obligatoria: sin ella no hay perfil activo y la API se comporta como en un
servidor (no arranca sin secretos propios).

```powershell
$env:SPRING_PROFILES_ACTIVE = "local"
$env:SPRING_DATASOURCE_URL = "jdbc:postgresql://localhost:5432/saasgym_db"
$env:SPRING_DATASOURCE_USERNAME = "postgres"
$env:SPRING_DATASOURCE_PASSWORD = "tu-clave-local"
$jwtBytes = New-Object byte[] 32
$jwtRng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
$jwtRng.GetBytes($jwtBytes)
$jwtRng.Dispose()
$env:JWT_SECRET = [Convert]::ToBase64String($jwtBytes)
```

Desde `SpartanGymAPI`:

```powershell
.\mvnw.cmd spring-boot:run
```

La API queda disponible en `http://localhost:8080`.

`JWT_SECRET` debe codificar al menos 32 bytes en Base64 estándar. Conserva la
misma clave entre reinicios para mantener válidas las sesiones existentes.
El perfil `local` tiene claves de respaldo (JWT y QR) exclusivamente para
desarrollo.

Fuera del perfil `local`, la API **no arranca** si falta `JWT_SECRET` o
`ATTENDANCE_QR_SECRET`, o si alguna tiene menos de 32 caracteres; el log dice
cuál. Se puede generar cada una con `openssl rand -base64 48`.

Para no repetir variables en cada terminal también puedes crear
`SpartanGymAPI/src/main/resources/application-local.properties`. Ese archivo
está excluido de Git y no debe contener credenciales que se quieran compartir.
Solo se carga con el perfil `local` activo (en un IDE, agrega
`SPRING_PROFILES_ACTIVE=local` a la configuración de ejecución).

### 3. Web

Desde `SpartanGymWeb`:

```powershell
npm ci
Copy-Item .env.example .env
npm run dev
```

En `.env`, para desarrollo local:

```dotenv
VITE_API_BASE_URL=http://localhost:8080/api
```

La web queda normalmente en `http://localhost:5173`.

### 4. Datos para probar

La base nueva no trae cuentas. Un comando crea «Gimnasio Demo», con socios, pagos, ventas y rutinas inventados, y con la contraseña que tú elijas: [docs/datos-demo.md](docs/datos-demo.md). Después se entra por `/g/gimnasio-demo`.

### 5. App Android

Abre `SpartanGymApp` desde Android Studio y espera la sincronización de Gradle.
La configuración actual requiere Android SDK 36.1 y un daemon Gradle con Java 21
(ver `app/build.gradle.kts` y `gradle/gradle-daemon-jvm.properties`).
Si Gradle no encuentra el SDK, crea `SpartanGymApp/local.properties` con una ruta
local, por ejemplo:

```properties
sdk.dir=C:\\Users\\TU_USUARIO\\AppData\\Local\\Android\\Sdk
```

La URL de la API se configura mediante propiedades de Gradle:

```powershell
.\gradlew.bat test
.\gradlew.bat assembleDebug -PSAASGYM_API_BASE_URL_DEBUG=http://10.0.2.2:8080/
```

`10.0.2.2` apunta al equipo anfitrión cuando se usa el emulador Android. En un
dispositivo físico debe usarse la IP accesible del equipo que ejecuta la API.

## Pruebas

```powershell
# API, desde SpartanGymAPI
.\mvnw.cmd test

# Web, desde SpartanGymWeb
npm run lint
npm run typecheck
npm test
npm run build

# App, desde SpartanGymApp
.\gradlew.bat test
```

Las pruebas de la API que usan PostgreSQL y Redis reales se saltan si no defines `SAASGYM_IT_DB_URL`, `SAASGYM_IT_DB_USER`, `SAASGYM_IT_DB_PASSWORD` y `SAASGYM_IT_REDIS_URL`. Usa una base aparte, solo para pruebas. En cada PR a `main`, [GitHub Actions](.github/workflows/ci.yml) corre las de las partes que cambiaron, con PostgreSQL y Redis reales.

## Equipo

| Persona | En qué trabajó |
| --- | --- |
| Gabriel García ([THEGABOALE](https://github.com/THEGABOALE)) | Base de la API, seguridad, pagos y membresías, migraciones, suscripciones y panel de plataforma, entrenamiento sin señal, despliegue |
| Jorge Cubillo ([JORGECUBILLO24](https://github.com/JORGECUBILLO24)) | Panel web, diseño de la app, horario y rachas, tienda con pedidos, biblioteca de ejercicios, cuentas y contraseñas |
| Julio ([jcsalamanca-uam](https://github.com/jcsalamanca-uam)) | Pruebas de calidad, validaciones y seguridad, avisos de vencimiento, sucursal principal, moneda por gimnasio |
| Nicolás | Primeras pantallas de la app |

## Configuración

<details>
<summary>Variables de producción</summary>

Se configuran en el proveedor de despliegue, nunca en Git. `render.yaml` define el servicio de la API y `SpartanGymWeb/.env.example` las variables de la web.

| Variable | Uso |
| --- | --- |
| `SPRING_PROFILES_ACTIVE` | `local` en desarrollo; en el servidor, `default` |
| `SPRING_DATASOURCE_URL` | URL JDBC de PostgreSQL |
| `SPRING_DATASOURCE_USERNAME` | Usuario de PostgreSQL |
| `SPRING_DATASOURCE_PASSWORD` | Contraseña de PostgreSQL |
| `JWT_SECRET` | Clave de firma de tokens (Base64, 32 caracteres o más; obligatoria fuera de local) |
| `APP_CORS_ORIGINS` | Orígenes web permitidos, separados por coma |
| `APP_WEB_RESET_PASSWORD_URL` | URL web para restablecer contraseñas |
| `ATTENDANCE_QR_SECRET` | Secreto HMAC para los QR (32 caracteres o más; obligatorio fuera de local) |
| `MAIL_USERNAME` y `MAIL_PASSWORD` | Credenciales SMTP/Brevo para correo |

</details>

<details>
<summary>Correo con Brevo</summary>

La API usa SMTP. Para Brevo configura en Render las variables `MAIL_USERNAME`
con el correo remitente verificado y `MAIL_PASSWORD` con la clave SMTP de
Brevo. Mantén `spring.mail.host=smtp-relay.brevo.com`, puerto `587` y TLS
habilitado; no guardes esas credenciales en Git.

</details>

<details>
<summary>Entrar a la web con Google</summary>

Crea un cliente OAuth de tipo aplicación web en Google Cloud y autoriza
`http://localhost:5173` como origen JavaScript para desarrollo. En producción,
autoriza el origen HTTPS real del frontend.

- API: configura `GOOGLE_CLIENT_ID` con el ID público del cliente.
- Web: configura `VITE_GOOGLE_CLIENT_ID` con el mismo ID en `SpartanGymWeb/.env`.
- API: configura `GOOGLE_ACCOUNT_LINKS` con las vinculaciones autorizadas en formato
  `sub=correo,sub=correo`. Cada correo debe corresponder a una cuenta activa de
  SaasGym y al correo verificado del token. Usa el identificador estable
  `sub` de Google, obtenido mediante un flujo verificado y revisado por el
  administrador. Reinicia la API y el servidor web tras cambiar la configuración.

El botón aparece al configurar el frontend. La API valida el token de Google y
emite la sesión habitual de SaasGym para la cuenta vinculada, con su rol
existente. El ID de cliente es público. Este flujo no requiere un secreto OAuth.

[Configurar el cliente web en Google Identity Services](https://developers.google.com/identity/gsi/web/guides/get-google-api-clientid)

</details>

<details>
<summary>Probar el QR en un celular físico</summary>

Genera un **QR de validación web** en recepción y escanéalo desde la pestaña
**QR** de Android con una cuenta de socio con membresía activa. Los códigos de
socio y de validación web cumplen funciones distintas. Mantén el código
completo, incluido su borde blanco, dentro del visor.

La web y Android deben usar la misma instancia de la API. La dirección
`10.0.2.2` funciona desde el emulador. Para un celular físico conectado a la
misma red que el equipo, usa la IP de red del equipo en el APK de depuración:

```powershell
cd SpartanGymApp
.\gradlew.bat assembleDebug "-PSAASGYM_API_BASE_URL_DEBUG=http://IP_DEL_EQUIPO:8080/"
```

Comprueba desde el celular que la API responde en esa dirección antes de probar
el QR. Si el código expira, genera uno nuevo en recepción.

</details>

<details>
<summary>Seguridad y errores de la API</summary>

- No subas `.env`, `application-local.properties`, `local.properties`, claves,
  keystores ni archivos generados por Android Studio.
- En producción usa un `JWT_SECRET` fuerte y exclusivo.
- `VITE_*` se incorpora al bundle público del navegador; nunca pongas secretos
  en esas variables.
- Para recibir errores estructurados, envía `Accept: application/problem+json`;
  sin ese encabezado la API conserva mensajes de texto para clientes antiguos.
  Las rutas protegidas responden `401` sin sesión y `403` sin permiso. Las
  credenciales incorrectas en el login responden `400` por contrato del cliente.

</details>

## Más documentación

- [Estado del trabajo](docs/ESTADO.md)
- [Guía de desarrollo](docs/DEVELOPMENT.md)
- [Migraciones](docs/MIGRACIONES.md)
- [Torniquetes y puertas](docs/PUERTAS.md)
- [Conectar otros sistemas](docs/INTEGRACIONES.md)
- [Facturación fiscal](docs/FACTURACION.md)
- [App con la marca de un gimnasio](docs/APP_CON_MARCA.md)
- [Licencia y origen de las animaciones](docs/ANIMACIONES.md)
- [Revisión del documento Postman](docs/REVISION_DISCREPANCIAS.md)
