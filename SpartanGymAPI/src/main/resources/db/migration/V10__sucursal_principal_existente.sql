-- V7 agregó la sucursal principal pero dejó sin ninguna a los gimnasios que ya existían.
-- Se marca una por gimnasio: la operativa con más socios asignados (a igualdad, por nombre).
-- Administración puede cambiarla después desde el panel.
UPDATE sucursales s
SET principal = TRUE
FROM (
    SELECT DISTINCT ON (su.gimnasio_id) su.id
    FROM sucursales su
    WHERE NOT EXISTS (
        SELECT 1 FROM sucursales p WHERE p.gimnasio_id = su.gimnasio_id AND p.principal
    )
    ORDER BY su.gimnasio_id,
             (su.estado = 'Operativa') DESC,
             (SELECT COUNT(*) FROM socios so WHERE so.sucursal_id = su.id) DESC,
             su.nombre,
             su.id
) elegida
WHERE s.id = elegida.id;
