-- HU-05: la contraseña que pone administración al registrar personal es temporal y debe
-- cambiarse en el primer inicio de sesión.
ALTER TABLE usuarios ADD COLUMN IF NOT EXISTS debe_cambiar_password BOOLEAN NOT NULL DEFAULT FALSE;

-- HU-06: cédula del socio, única dentro de cada gimnasio (dos gimnasios pueden tener al
-- mismo socio). Opcional para no romper los socios que ya existen.
ALTER TABLE socios ADD COLUMN IF NOT EXISTS cedula VARCHAR(20);
CREATE UNIQUE INDEX IF NOT EXISTS ux_socios_gimnasio_cedula
    ON socios (gimnasio_id, cedula) WHERE cedula IS NOT NULL;
