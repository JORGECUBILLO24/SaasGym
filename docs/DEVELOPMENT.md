# Desarrollo, pruebas y CI

## Ejecutar localmente
Requisitos sugeridos: Java 21, Maven Wrapper incluido, Node.js 22, PostgreSQL y Android SDK para la app.
- API: configurar `SPRING_DATASOURCE_URL`, usuario y contraseña; la base vacía la arma Flyway al arrancar (ver docs/MIGRACIONES.md). `cd SpartanGymAPI && SPRING_PROFILES_ACTIVE=local ./mvnw spring-boot:run` (en PowerShell: `$env:SPRING_PROFILES_ACTIVE = "local"` antes). No hay perfil activo por defecto: fuera de `local` la API exige `JWT_SECRET` (Base64 de 32 bytes o más) y `ATTENDANCE_QR_SECRET` (32 caracteres o más).
- Web: `cd SpartanGymWeb && npm ci && npm run dev`, con `VITE_API_BASE_URL`.
- Android: abrir `SpartanGymApp` con Android Studio o ejecutar `./gradlew testDebugUnitTest assembleDebug`.
- Redis opcional: configurar `APP_QR_SESSION_STORE=redis` y `SPRING_DATA_REDIS_URL` para compartir sesiones QR. Por defecto queda `memory`.

## Datos de demostración
Para cargar un «Gimnasio Demo» con datos inventados hay un comando que se ejecuta a mano: ver docs/datos-demo.md.

## La cuenta de plataforma
Los gimnasios se administran con una cuenta aparte, que no pertenece a ninguno y entra por `/plataforma/acceso`. La API la crea sola al arrancar, con el correo de `PLATAFORMA_ADMIN_EMAIL` y la contraseña del único superadmin activo que haya en un gimnasio, que pasa a administrador del suyo. El log dice si se creó o por qué no, sin mostrar el correo. En su primer inicio pide cambiar la contraseña.

Lo que sigue se hace a mano en la base. Ningún paso escribe una contraseña: se copia el hash de una cuenta cuya contraseña conozcas.

**Base nueva, sin ningún superadmin.** Crear antes una cuenta cualquiera desde la web y después:

```sql
INSERT INTO usuarios (gimnasio_id, email, password_hash, rol_id, activo, debe_cambiar_password)
SELECT '00000000-0000-4000-8000-000000000001', 'CORREO_DE_LA_PLATAFORMA', u.password_hash, r.id, TRUE, TRUE
FROM usuarios u, roles r
WHERE u.email = 'CORREO_DE_LA_CUENTA_CONOCIDA' AND r.nombre = 'ROLE_SUPERADMIN';
```

**Contraseña olvidada, o cuenta inactiva.** «Olvidé mi contraseña» no sirve para esta cuenta:

```sql
UPDATE usuarios p
SET password_hash = u.password_hash, activo = TRUE, debe_cambiar_password = TRUE, auth_version = p.auth_version + 1
FROM usuarios u
WHERE p.gimnasio_id = '00000000-0000-4000-8000-000000000001' AND p.email = 'CORREO_DE_LA_PLATAFORMA'
  AND u.email = 'CORREO_DE_LA_CUENTA_CONOCIDA';
```

**Bloqueada por intentos fallidos.** Ocho contraseñas malas hacen esperar 15 minutos, también si las escribió otra persona, y ningún administrador puede desbloquearla. Se espera, o se borran los intentos (el correo, en minúsculas):

```sql
DELETE FROM auth_rate_limit_intentos
WHERE clave_hash = encode(sha256(convert_to('login:CORREO_DE_LA_PLATAFORMA', 'UTF8')), 'hex');
```

## CI
`.github/workflows/ci.yml` ejecuta build/test API con PostgreSQL temporal, npm lint/build y pruebas Android. El workflow usa únicamente secretos ficticios de pruebas. Después de publicar cambios, comprobar los logs de Actions y corregir fallos hasta obtener verde; esta propuesta no afirma que el pipeline ya haya pasado.

## Reglas del repositorio
No subir claves ni archivos `.env`, `.idea`, `.gradle`, `node_modules` o salidas de compilación. Abrir PR para revisiones, proteger main y no fusionar CI rojo. Versionar migraciones de BD y documentar los cambios irreversibles. 
