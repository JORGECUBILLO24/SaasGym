-- Los GIF de la biblioteca no tenían licencia conocida: salen y entran animaciones CC0.
-- Origen, commit y licencia en docs/ANIMACIONES.md.
-- Ruta nueva (/animaciones/<codigo>.webp) para que nadie siga viendo los GIF guardados.
--
-- Solo cambia la columna gif_url de las filas que apuntan a un GIF de la API, sea de la
-- biblioteca o creada a mano. No borra ejercicios, rutinas ni historial.
-- Quedan sin animación los ejercicios cuyo dibujo nuevo no corresponde: una demostración
-- equivocada puede lastimar a alguien.
UPDATE ejercicios e
SET gif_url = CASE
    WHEN EXISTS (SELECT 1 FROM ejercicios b WHERE b.codigo = substring(e.gif_url FROM '[0-9]{4}'))
     AND substring(e.gif_url FROM '[0-9]{4}') NOT IN (
        '0040', '0051', '0059', '0066', '0098', '0149', '0170', '0221', '0231', '0240',
        '0309', '0323', '0359', '0365', '0366', '0371', '0397', '0458', '0492', '0496',
        '0691', '0696', '0697', '0727', '0755', '0763', '0769', '0815', '0816', '1264',
        '1275', '1370', '1772', '2400', '2803', '2804', '3012', '3019', '3167', '3168'
     )
    THEN '/animaciones/' || substring(e.gif_url FROM '[0-9]{4}') || '.webp'
END
WHERE e.gif_url ~ '^/gifs/[0-9]{4}\.gif$';
