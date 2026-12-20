-- Días de la semana que abre cada sucursal, elegidos en la web con botones (LU, MA, MI, JU, VI, SA,
-- DO), guardados en orden y separados por comas. Las sucursales existentes quedan abiertas todos
-- los días, que es lo que la web mostraba hasta ahora («Lu - Do»).
ALTER TABLE sucursales
    ADD COLUMN IF NOT EXISTS dias_atencion VARCHAR(20) NOT NULL DEFAULT 'LU,MA,MI,JU,VI,SA,DO';

ALTER TABLE sucursales
    ADD CONSTRAINT ck_sucursales_dias_atencion
    CHECK (dias_atencion ~ '^(LU|MA|MI|JU|VI|SA|DO)(,(LU|MA|MI|JU|VI|SA|DO))*$');
