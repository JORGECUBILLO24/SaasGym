# Desarrollo, pruebas y CI

## Ejecutar localmente
Requisitos sugeridos: Java 21, Maven Wrapper incluido, Node.js 22, PostgreSQL y Android SDK para la app.
- API: configurar `SPRING_DATASOURCE_URL`, usuario y contraseña; la base vacía la arma Flyway al arrancar (ver docs/MIGRACIONES.md). `cd SpartanGymAPI && SPRING_PROFILES_ACTIVE=local ./mvnw spring-boot:run` (en PowerShell: `$env:SPRING_PROFILES_ACTIVE = "local"` antes). No hay perfil activo por defecto: fuera de `local` la API exige `JWT_SECRET` y `ATTENDANCE_QR_SECRET` de 32 caracteres o más.
- Web: `cd SpartanGymWeb && npm ci && npm run dev`, con `VITE_API_BASE_URL`.
- Android: abrir `SpartanGymApp` con Android Studio o ejecutar `./gradlew testDebugUnitTest assembleDebug`.
- Redis opcional: configurar `APP_QR_SESSION_STORE=redis` y `SPRING_DATA_REDIS_URL` para compartir sesiones QR. Por defecto queda `memory`.

## CI
`.github/workflows/ci.yml` ejecuta build/test API con PostgreSQL temporal, npm lint/build y pruebas Android. El workflow usa únicamente secretos ficticios de pruebas. Después de publicar cambios, comprobar los logs de Actions y corregir fallos hasta obtener verde; esta propuesta no afirma que el pipeline ya haya pasado.

## Reglas del repositorio
No subir claves ni archivos `.env`, `.idea`, `.gradle`, `node_modules` o salidas de compilación. Abrir PR para revisiones, proteger main y no fusionar CI rojo. Versionar migraciones de BD y documentar los cambios irreversibles. 
