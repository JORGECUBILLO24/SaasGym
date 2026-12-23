-- Lo que cada gimnasio cambia de su página pública (/g/:slug). Sin fila, la página queda como siempre.
-- Las fotos van en su propia columna: pesan, y la página las pide después del texto.
CREATE TABLE paginas_gimnasio (
    gimnasio_id UUID PRIMARY KEY REFERENCES gimnasios (id),
    contenido_json TEXT NOT NULL,
    fotos_json TEXT NOT NULL,
    actualizada_en TIMESTAMPTZ NOT NULL DEFAULT now()
);
