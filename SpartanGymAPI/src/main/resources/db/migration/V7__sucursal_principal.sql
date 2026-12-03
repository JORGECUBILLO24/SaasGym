ALTER TABLE sucursales
    ADD COLUMN principal BOOLEAN NOT NULL DEFAULT FALSE;

CREATE UNIQUE INDEX ux_sucursales_gimnasio_principal
    ON sucursales (gimnasio_id)
    WHERE principal;
