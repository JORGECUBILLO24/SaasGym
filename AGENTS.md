# SaasGym: guía para agentes de IA

**Lee primero [`docs/ESTADO.md`](docs/ESTADO.md):** qué es, qué está en producción y qué falta.

## Estructura

| Carpeta | Qué es |
| --- | --- |
| `SpartanGymAPI` | API Spring Boot. Migraciones en `src/main/resources/db/migration/`. |
| `SpartanGymWeb` | Web React + Vite. |
| `SpartanGymApp` | App Android (Kotlin, Compose), paquete `com.saasgym.app`. |
| `docs` | Estado, arquitectura, migraciones, desarrollo y planes. |

Las carpetas conservan el nombre con que empezó el proyecto.

## Compilar y probar

Hace falta JDK 21, Node.js 22.13 o superior y el SDK de Android. En Windows usa `mvnw.cmd` y `gradlew.bat`.

```bash
# API
cd SpartanGymAPI && ./mvnw test
SPRING_PROFILES_ACTIVE=local ./mvnw spring-boot:run   # necesita PostgreSQL

# Web
cd SpartanGymWeb && npm ci
npm run lint && npm run typecheck && npm test && npm run build

# App
cd SpartanGymApp && ./gradlew testDebugUnitTest assembleDebug
```

Las pruebas de integración de la API se saltan si no defines `SAASGYM_IT_DB_URL`, `SAASGYM_IT_DB_USER`, `SAASGYM_IT_DB_PASSWORD` y `SAASGYM_IT_REDIS_URL`. Usa una base solo para pruebas, nunca la de producción. Variables de entorno: ver el [`README`](README.md).

## Reglas

- Nadie hace push a `main`. Todo va en una rama y un PR; el merge lo hace una persona.
- No toques ramas de otras personas sin permiso.
- Nunca force push ni reescribas el historial.
- Una migración que ya está aplicada no se edita: se crea otra. Antes de numerar, mira la carpeta y los PR abiertos.
- Respaldo en Neon antes de publicar una migración.
- Una entidad o consulta nueva con datos de un gimnasio necesita una prueba con dos gimnasios.
- Conventional commits en español, como los del repo: `fix(web): ...`, `feat(app): ...`, `docs: ...`.
- Sin firmas de IA ni `Co-Authored-By`, ni en commits ni en PR.
- Ninguna clave, contraseña, correo personal ni dato de clientes en el código, los documentos o los issues: el repositorio es público.
- Una vulnerabilidad que se pueda aprovechar no se publica en un issue ni en un PR: se le dice en privado a quien mantiene el repo.
- Pruebas antes que el código, y en verde antes de abrir el PR.
