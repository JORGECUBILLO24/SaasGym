-- Envíos que ya se guardaron, por su Idempotency-Key: si la respuesta se pierde y el cliente
-- reintenta, la API devuelve lo mismo sin volver a cobrar ni crear nada.
--
-- La fila se anota en la misma transacción que el cambio: o quedan los dos o ninguno, y dos envíos
-- a la vez con la misma clave chocan en la llave primaria. Se borran a los pocos días.
CREATE TABLE envios_procesados (
    gimnasio_id UUID NOT NULL REFERENCES gimnasios(id),
    usuario_id UUID NOT NULL,
    clave VARCHAR(80) NOT NULL,
    -- SHA-256 de la operación y sus datos: la misma clave no sirve para otra cosa.
    huella CHAR(64) NOT NULL,
    respuesta TEXT,
    creado TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_envios_procesados PRIMARY KEY (gimnasio_id, usuario_id, clave)
);

CREATE INDEX ix_envios_procesados_creado ON envios_procesados (creado);
