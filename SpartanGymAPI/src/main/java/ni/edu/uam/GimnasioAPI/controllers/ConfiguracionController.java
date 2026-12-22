package ni.edu.uam.GimnasioAPI.controllers;

import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.services.ConfiguracionAppService;
import ni.edu.uam.GimnasioAPI.util.ValidadorConfiguracion;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.security.core.Authentication;

import java.util.Map;
import java.util.Set;
import java.util.LinkedHashMap;

@RestController
@RequestMapping("/api/configuracion")
@RequiredArgsConstructor
public class ConfiguracionController {

    // Si una petición no las manda, se conservan: guardar otra cosa no puede dejar al gimnasio sin marca.
    private static final Set<String> CONFIGURACION_DE_MARCA = Set.of(
            "gymName", "appName", "appLogo", "appLogoNombre",
            "logoPrincipal", "logoPrincipalNombre", "logoAcceso", "logoAccesoNombre",
            "fondoLogin", "accentColor", "accentHoverColor", "accentSoftColor"
    );

    private final ConfiguracionAppService service;

    @GetMapping
    public ResponseEntity<Map<String, Object>> obtener() {
        return ResponseEntity.ok(service.obtener());
    }

    @PutMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPERADMIN')")
    public ResponseEntity<Map<String, Object>> guardar(
            @RequestBody Map<String, Object> configuracion,
            Authentication auth
    ) {
        Map<String, Object> actual = service.obtener();
        Map<String, Object> cambios = configuracion == null ? new LinkedHashMap<>() : new LinkedHashMap<>(configuracion);
        CONFIGURACION_DE_MARCA.forEach(clave -> {
            if (!cambios.containsKey(clave) && actual.containsKey(clave)) {
                cambios.put(clave, actual.get(clave));
            }
        });

        ValidadorConfiguracion.validar(cambios, actual);
        return ResponseEntity.ok(service.guardar(cambios, auth));
    }
}
