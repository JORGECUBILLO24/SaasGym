-- Verificación del correo al crear una cuenta desde la web: la persona escribe el código de
-- 6 dígitos que le llega al correo y recién entonces puede entrar. Las cuentas que ya existen
-- (y las que crea el personal del gimnasio) quedan verificadas.
ALTER TABLE usuarios
    ADD COLUMN IF NOT EXISTS correo_verificado BOOLEAN NOT NULL DEFAULT TRUE;

-- Un código vigente por usuario. Se guarda solo su hash; vence, cuenta intentos y se puede
-- reenviar con una espera mínima entre envíos.
CREATE TABLE codigos_verificacion_correo (
    usuario_id UUID PRIMARY KEY REFERENCES usuarios(id) ON DELETE CASCADE,
    gimnasio_id UUID NOT NULL REFERENCES gimnasios(id),
    codigo_hash VARCHAR(64) NOT NULL,
    expira_en TIMESTAMP NOT NULL,
    intentos INTEGER NOT NULL DEFAULT 0,
    enviado_en TIMESTAMP NOT NULL
);
