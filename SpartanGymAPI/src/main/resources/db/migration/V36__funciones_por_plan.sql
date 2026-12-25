-- Qué funciones de la app abre cada plan. Los planes que ya existen las conservan, para no quitarle
-- nada a quien ya pagó; en los nuevos las activa el administrador.
ALTER TABLE tipos_membresia
    ADD COLUMN incluye_comidas BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN incluye_foto_fisico BOOLEAN NOT NULL DEFAULT TRUE;

ALTER TABLE tipos_membresia
    ALTER COLUMN incluye_comidas SET DEFAULT FALSE,
    ALTER COLUMN incluye_foto_fisico SET DEFAULT FALSE;
