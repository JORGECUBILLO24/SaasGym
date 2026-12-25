#!/usr/bin/env bash
# Copia cifrada de la base de datos: la hace, la sube, la baja, la restaura en una base vacía y borra las viejas.
# Cómo configurarlo y cómo recuperar datos: docs/OPERACION.md
#
#   BASE_URL        postgresql://… de la base que se respalda (sin «-pooler» en Neon)
#   BASE_PRUEBA_URL postgresql://… de una base VACÍA y desechable donde se comprueba la copia
#   CLAVE_RESPALDO  contraseña con la que se cifra. Sin ella la copia no se puede leer.
#   DESTINO         s3://bucket/carpeta o una carpeta de este equipo
#   S3_ENDPOINT     solo si no es Amazon (Cloudflare R2, Backblaze…)
set -euo pipefail

: "${BASE_URL:?}" "${BASE_PRUEBA_URL:?}" "${CLAVE_RESPALDO:?}" "${DESTINO:?}"
DIAS=30
MESES=12
if [ "$BASE_URL" = "$BASE_PRUEBA_URL" ]; then
  echo "BASE_PRUEBA_URL es la misma base que se respalda." >&2; exit 1
fi

trabajo=$(mktemp -d)
trap 'rm -rf "$trabajo"' EXIT
umask 077
s3() { aws s3 ${S3_ENDPOINT:+--endpoint-url "$S3_ENDPOINT"} "$@"; }
subir() { case "$DESTINO" in s3://*) s3 cp --only-show-errors "$1" "$DESTINO/$2" ;; *) mkdir -p "$(dirname "$DESTINO/$2")" && cp "$1" "$DESTINO/$2" ;; esac; }
bajar() { case "$DESTINO" in s3://*) s3 cp --only-show-errors "$DESTINO/$1" "$2" ;; *) cp "$DESTINO/$1" "$2" ;; esac; }
listar() { case "$DESTINO" in s3://*) s3 ls "$DESTINO/$1/" | awk '{print $4}' ;; *) ls "$DESTINO/$1" 2>/dev/null ;; esac || true; }
borrar() { case "$DESTINO" in s3://*) s3 rm --only-show-errors "$DESTINO/$1" ;; *) rm -f "$DESTINO/$1" ;; esac; }
contar() { psql "$1" -XAtqc "SELECT (SELECT COUNT(*) FROM gimnasios) || '/' || (SELECT COUNT(*) FROM usuarios) || '/' || (SELECT COUNT(*) FROM pagos) || '/' || (SELECT MAX(installed_rank) FROM flyway_schema_history)"; }

hoy=$(date -u +%F)
nombre="saasgym-$hoy.dump.gpg"

echo "1/5 Copiando la base"
pg_dump "$BASE_URL" --format=custom --no-owner --no-privileges --schema=public --extension='uuid-ossp' --file="$trabajo/base.dump"

echo "2/5 Cifrando y subiendo"
printf '%s' "$CLAVE_RESPALDO" > "$trabajo/clave"
gpg --batch --quiet --homedir "$(mkdir -p "$trabajo/gpg" && echo "$trabajo/gpg")" --pinentry-mode loopback --passphrase-file "$trabajo/clave" \
  --symmetric --cipher-algo AES256 --output "$trabajo/$nombre" "$trabajo/base.dump"
rm "$trabajo/base.dump"
subir "$trabajo/$nombre" "diario/$nombre"
if [ "$(date -u +%d)" = "01" ]; then subir "$trabajo/$nombre" "mensual/$nombre"; fi
tamano=$(stat -c %s "$trabajo/$nombre")
rm "$trabajo/$nombre"

echo "3/5 Comprobando que se puede restaurar"
if [ "$(psql "$BASE_PRUEBA_URL" -XAtqc "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = 'public'")" != "0" ]; then
  echo "La base de prueba no está vacía: no se toca." >&2; exit 1
fi
bajar "diario/$nombre" "$trabajo/bajado.gpg"
gpg --batch --quiet --homedir "$trabajo/gpg" --pinentry-mode loopback --passphrase-file "$trabajo/clave" \
  --decrypt --output "$trabajo/bajado.dump" "$trabajo/bajado.gpg"
psql "$BASE_PRUEBA_URL" -Xq -v ON_ERROR_STOP=1 -c 'SET client_min_messages = warning' -c 'DROP SCHEMA public CASCADE'
pg_restore --dbname="$BASE_PRUEBA_URL" --no-owner --no-privileges --exit-on-error "$trabajo/bajado.dump"
# Mientras se copiaba pudo entrar alguien: la copia no puede traer más que la base ni venir vacía.
IFS=/ read -r g1 u1 p1 v1 <<< "$(contar "$BASE_URL")"
IFS=/ read -r g2 u2 p2 v2 <<< "$(contar "$BASE_PRUEBA_URL")"
if [ "$v1" != "$v2" ] || [ "$g2" -lt 1 ] || [ "$g2" -gt "$g1" ] || [ $((u1 - u2)) -gt 100 ] || [ $((p1 - p2)) -gt 100 ]; then
  echo "La copia restaurada no coincide con la base." >&2; exit 1
fi

echo "4/5 Borrando las viejas (diarias de más de $DIAS días, mensuales de más de $MESES meses)"
viejas() {
  local limite="$2" archivo dia
  for archivo in $(listar "$1"); do
    dia=${archivo#saasgym-}; dia=${dia%.dump.gpg}
    if [[ "$dia" =~ ^[0-9]{4}-[0-9]{2}-[0-9]{2}$ && "$dia" < "$limite" ]]; then borrar "$1/$archivo"; echo "   $1/$archivo"; fi
  done
}
viejas diario "$(date -u -d "-$DIAS days" +%F)"
viejas mensual "$(date -u -d "-$MESES months" +%F)"

echo "5/5 Anotándolo en la plataforma"
psql "$BASE_URL" -Xq -v ON_ERROR_STOP=1 -c "INSERT INTO respaldos (tamano_bytes) VALUES ($tamano)" \
  || echo "La copia está hecha, pero no se pudo anotar (¿falta la migración V40?)."
echo "Respaldo de $hoy listo y comprobado."
