package ni.edu.uam.GimnasioAPI.controllers;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * Ruta de salud para el health check de Render. Es pública y no pide gimnasio: desde que la API
 * es multi-gimnasio, /api/configuracion responde 400 sin X-Gimnasio-Slug, y con ese 400 Render
 * puede dar por fallido un despliegue que en realidad arrancó bien.
 *
 * No consulta la base a propósito: Flyway ya la valida al arrancar, y si Neon tarda en despertar
 * un health check que dependa de ella haría reiniciar una API sana.
 */
@RestController
public class SaludController {

    @GetMapping("/api/salud")
    public ResponseEntity<Map<String, String>> salud() {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(Map.of("estado", "ok"));
    }
}
