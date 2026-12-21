-- Editar una rutina borra sus filas de detalle_rutinas y las vuelve a crear. Como
-- ejercicios_completados apuntaba a esas filas con ON DELETE CASCADE, cada edición borraba
-- el avance y el historial del socio. Ahora depende de la rutina y del ejercicio: borrar la
-- rutina (o al socio) sigue borrando sus completados; editarla, no.
DO $$
DECLARE
    restriccion TEXT;
BEGIN
    -- Se busca por la tabla referenciada y no por nombre: una base armada a mano antes de
    -- Flyway podría tener la llave con otro, y el borrado en cascada seguiría activo.
    FOR restriccion IN
        SELECT conname FROM pg_constraint
        WHERE contype = 'f'
          AND conrelid = 'ejercicios_completados'::regclass
          AND confrelid = 'detalle_rutinas'::regclass
    LOOP
        EXECUTE format('ALTER TABLE ejercicios_completados DROP CONSTRAINT %I', restriccion);
    END LOOP;
END $$;

ALTER TABLE ejercicios_completados
    ADD CONSTRAINT fk_ec_rutina FOREIGN KEY (rutina_id) REFERENCES rutinas (id) ON DELETE CASCADE,
    ADD CONSTRAINT fk_ec_ejercicio FOREIGN KEY (ejercicio_id) REFERENCES ejercicios (id);
