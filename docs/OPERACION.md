# Operación: respaldos, correo, avisos y servidor

Lo que hay que encender una vez para que SaasGym se pueda vender con tranquilidad. El estado de cada cosa se ve en la plataforma, en **Sistema**.

## Respaldos automáticos

Cada día, a las 2:17 a. m., GitHub copia la base, la cifra, la guarda fuera de GitHub, la baja y la restaura en una base vacía para comprobar que sirve. Guarda 30 días y, además, la del día 1 de cada mes durante 12 meses.

### Encenderlo

1. Crea un almacén privado compatible con S3 (Cloudflare R2, Backblaze B2 o Amazon S3) y una llave que solo entre a ese almacén.
2. En el repositorio que publica (el fork), en **Settings → Secrets and variables → Actions → Secrets**:

   | Secreto | Qué es |
   | --- | --- |
   | `RESPALDO_BASE_URL` | Conexión de Neon, `postgresql://…?sslmode=require`, **sin** `-pooler` en el nombre |
   | `RESPALDO_CLAVE` | Una contraseña larga para cifrar. **Guárdala también fuera de GitHub**: sin ella las copias no se pueden abrir |
   | `RESPALDO_DESTINO` | `s3://nombre-del-almacen/saasgym` |
   | `RESPALDO_S3_ENDPOINT` | La dirección que da el proveedor. En Amazon, se deja sin poner |
   | `RESPALDO_S3_LLAVE` y `RESPALDO_S3_SECRETO` | La llave del almacén |

3. En **Variables**, crea `RESPALDO_ACTIVO` con el valor `si`.
4. En **Actions → Respaldo de la base → Run workflow**, hazlo una vez a mano y mira que termine en verde.

En un repositorio público, GitHub apaga las tareas programadas si pasan 60 días sin cambios. Si el respaldo se atrasa más de dos días, llega un correo y se ve en **Sistema**.

### Recuperar

1. En Neon, crea una base o rama **nueva**. No restaures encima de la de producción.
2. Baja el archivo del día y restáuralo (PostgreSQL 18):

   ```bash
   gpg --decrypt --output base.dump saasgym-AAAA-MM-DD.dump.gpg   # pide RESPALDO_CLAVE
   psql "$BASE_NUEVA" -c 'DROP SCHEMA public CASCADE'              # solo en la base nueva
   pg_restore --dbname="$BASE_NUEVA" --no-owner --no-privileges --exit-on-error base.dump
   ```

3. Entra con la API apuntando a la base nueva, revisa y solo entonces cambia `SPRING_DATASOURCE_URL` en Render.

## Correo

Render no deja salir por SMTP: hace falta un proveedor con API.

1. Cuenta en Brevo o Resend, con el remitente o el dominio verificado.
2. En Render: `MAIL_PROVIDER` (`brevo` o `resend`), `MAIL_API_KEY`, `MAIL_FROM`, y `APP_VERIFICAR_CORREO` en `true`.

Cada correo se intenta tres veces. Los avisos que no salen se guardan y se reintentan a los 5 minutos, 30 minutos, 2 horas y 12 horas. Los que llevan un código, un enlace o una contraseña no se guardan: la persona pide otro.

## Avisos de fallos

Cada error del servidor aparece en **Sistema** y llega por correo a quien administra la plataforma, como mucho una vez al día por cada error distinto. No lleva datos de clientes.

Si el servidor entero se cae, no puede avisar. Para eso hace falta un vigilante de fuera (UptimeRobot, Better Stack u otro) que consulte `https://TU-API/api/salud` cada 5 minutos y avise si no contesta `200`.

## Que el servidor no se duerma

El plan gratis de Render se apaga a los 15 minutos sin uso y la primera persona espera cerca de un minuto. Para cobrarle a un gimnasio conviene un plan de pago: en Render, **Settings → Instance Type**. No hay que cambiar nada en el código. Las tareas automáticas (vencimientos, avisos, reintentos) también corren al despertar, así que en el plan gratis no se pierden, pero se atrasan.

Con el servidor siempre encendido, la base también: las tareas la consultan cada pocos minutos y Neon no llega a pausarse. Mira el consumo del primer mes en Neon; puede hacer falta su plan de pago.

## Código al entrar en la plataforma

En **Mi cuenta → Código al entrar**. Desde ahí se ven todos los gimnasios: actívalo antes de tener clientes.

- Se pierde el teléfono: entra con un código de respaldo y vuelve a activarlo.
- Se pierden el teléfono y los códigos, o cambió `JWT_SECRET` y no hay códigos: en la consola de Neon, `DELETE FROM segundo_factor WHERE usuario_id = (SELECT id FROM usuarios WHERE email = '…');`. Después se entra solo con la contraseña.
