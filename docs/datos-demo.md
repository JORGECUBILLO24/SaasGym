# Gimnasio Demo (datos de ejemplo)

Un comando crea el gimnasio «Gimnasio Demo» con datos inventados para enseñar el sistema. Se ejecuta a mano: arrancar la API no carga nada, y no es una migración.

## Antes

- La base tiene que estar creada y migrada: la API debe haber arrancado al menos una vez contra ella. El comando no corre Flyway.
- Java 21 (como el resto de la API, ver docs/DEVELOPMENT.md).
- Elige una contraseña para las cuentas demo: la misma para las 36. Cumple las reglas de la API (8 o más caracteres, no de las comunes). No la escribas en el repo.

## Cómo se ejecuta

Desde `SpartanGymAPI`, con la base de destino en variables de entorno. No hay valores por defecto: sin ellas no se conecta a nada.

Git Bash (`read -s` evita que las claves queden en el historial):

```bash
export SPRING_DATASOURCE_URL='jdbc:postgresql://localhost:5432/saasgym_db'
export SPRING_DATASOURCE_USERNAME='<usuario>'
read -rsp 'Clave de la base: ' SPRING_DATASOURCE_PASSWORD && export SPRING_DATASOURCE_PASSWORD
read -rsp 'Contraseña de las cuentas demo: ' DEMO_PASSWORD && export DEMO_PASSWORD
./mvnw -q compile spring-boot:run -Dspring-boot.run.main-class=ni.edu.uam.GimnasioAPI.demo.CargarDatosDemo
unset SPRING_DATASOURCE_PASSWORD DEMO_PASSWORD
```

PowerShell:

```powershell
$env:SPRING_DATASOURCE_URL = 'jdbc:postgresql://localhost:5432/saasgym_db'
$env:SPRING_DATASOURCE_USERNAME = '<usuario>'
$env:SPRING_DATASOURCE_PASSWORD = '<clave de la base>'
$env:DEMO_PASSWORD = '<contraseña de las cuentas demo>'
.\mvnw -q compile spring-boot:run "-Dspring-boot.run.main-class=ni.edu.uam.GimnasioAPI.demo.CargarDatosDemo"
Remove-Item Env:SPRING_DATASOURCE_PASSWORD, Env:DEMO_PASSWORD
```

**Base remota:** lo mismo, cambiando la URL por `jdbc:postgresql://<host>/<base>?sslmode=require` y usando su usuario y clave. La clave no va dentro de la URL. Haz antes un respaldo. La primera carga remota puede tardar unos minutos.

Si algo falla, no queda nada a medias: todo va en una transacción.

## Qué crea

Solo inserta filas del gimnasio nuevo; no modifica ni borra las de nadie.

- Gimnasio `gimnasio-demo`, en córdobas y **sin cobro** (no tiene suscripción, así que no puede suspenderse por pago).
- 2 sucursales: Centro (principal) y Masaya.
- Personal: 1 administrador, 2 recepcionistas y 3 entrenadores.
- 30 socios: 20 activos, 5 a punto de vencer y 5 vencidos.
- 4 planes, sus pagos y las asistencias de los últimos 90 días.
- 12 productos, sus ventas (con su ingreso en caja) y algunos gastos.
- 12 rutinas, 6 chats con el entrenador y avisos.

Las cuentas: `admin@demo.saasgym.test`, `recepcion.centro@…`, `recepcion.masaya@…`, `entrenador1@…` a `entrenador3@…` y `socio01@…` a `socio30@…`. Se entra por `/g/gimnasio-demo`.

## Si ya existe

Si hay un gimnasio con el slug `gimnasio-demo`, avisa y no cambia nada: ni los datos ni la contraseña.

## Ten en cuenta

- Las fechas salen del día en que se ejecuta y no se renuevan solas. En unas semanas habrá más socios vencidos.
- La API real trata el gimnasio como a cualquiera: al vencer una membresía intenta enviar el correo a la dirección `.test`, que no existe.
- En `/plataforma` aparece en la lista y suma en las cifras de gimnasios y socios activos.
- En local, las horas se ven como en producción si la API corre en UTC (`JAVA_TOOL_OPTIONS=-Duser.timezone=UTC`).

## Cómo quitarlo

No hay un borrado simple: sus datos están en muchas tablas enlazadas y la aplicación no borra gimnasios. Para sacarlo de circulación, suspéndelo desde `/plataforma`: nadie puede entrar. En una base local de pruebas, borra la base.
