-- El mismo ejercicio puede ir en días distintos de una rutina (press banca lunes y jueves), así que
-- cada renglón pasa a tener llave propia. No se cambia ni se borra ninguno de los que ya existen.
ALTER TABLE detalle_rutinas ADD COLUMN id UUID NOT NULL DEFAULT gen_random_uuid();

DO $$
DECLARE
    llave TEXT;
BEGIN
    -- Se busca por tipo y no por nombre: una base armada a mano antes de Flyway podría llamarla distinto.
    SELECT conname INTO llave FROM pg_constraint
    WHERE contype = 'p' AND conrelid = 'detalle_rutinas'::regclass;
    IF llave IS NOT NULL THEN
        EXECUTE format('ALTER TABLE detalle_rutinas DROP CONSTRAINT %I', llave);
    END IF;
END $$;

ALTER TABLE detalle_rutinas ADD CONSTRAINT detalle_rutinas_pkey PRIMARY KEY (id);

-- Lo que no puede repetirse es el mismo ejercicio el mismo día. Las filas viejas sin dia_semana
-- cuentan como un solo "día" (un índice normal dejaría repetirlas, porque NULL no es igual a NULL).
CREATE UNIQUE INDEX detalle_rutinas_ejercicio_por_dia
    ON detalle_rutinas (rutina_id, ejercicio_id, (COALESCE(dia_semana, 0)));
