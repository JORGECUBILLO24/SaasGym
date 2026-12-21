package ni.edu.uam.GimnasioAPI.services;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ni.edu.uam.GimnasioAPI.exceptions.ConflictoException;
import ni.edu.uam.GimnasioAPI.models.ConfiguracionApp;
import ni.edu.uam.GimnasioAPI.models.Gimnasio;
import ni.edu.uam.GimnasioAPI.repositories.ConfiguracionAppRepository;
import ni.edu.uam.GimnasioAPI.repositories.GimnasioRepository;
import ni.edu.uam.GimnasioAPI.security.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class ConfiguracionAppService {

    private static final int CONFIG_ID = 1;

    private final ConfiguracionAppRepository repository;
    private final GimnasioRepository gimnasioRepository;
    private final ObjectMapper objectMapper;

    @Transactional(readOnly = true)
    public Map<String, Object> obtener() {
        return delGimnasioActual()
                .map(ConfiguracionApp::getConfiguracionJson)
                .map(this::leerJson)
                .orElseGet(LinkedHashMap::new);
    }

    @Transactional
    public Map<String, Object> guardar(Map<String, Object> configuracion) {
        Map<String, Object> normalizada = configuracion == null
                ? new LinkedHashMap<>()
                : new LinkedHashMap<>(configuracion);
        UUID gimnasioId = TenantContext.gimnasioActual();
        if (normalizada.get("gymName") instanceof String nombre) {
            normalizada.put("gymName", nombre.trim());
            if (!Objects.equals(nombre.trim(), obtener().get("gymName"))) {
                renombrarGimnasio(gimnasioId, nombre.trim());
            }
        }
        repository.guardarDelGimnasio(gimnasioId, CONFIG_ID, escribirJson(normalizada));
        return normalizada;
    }

    /** El nombre también vive en la tabla de gimnasios, donde no se puede repetir: se cambian juntos. */
    private void renombrarGimnasio(UUID gimnasioId, String nombre) {
        if (gimnasioRepository.existsByNombreComercialIgnoreCaseAndIdNot(nombre, gimnasioId)) {
            throw new ConflictoException("Ya hay otro gimnasio registrado con ese nombre.");
        }
        Gimnasio gimnasio = gimnasioRepository.findById(gimnasioId)
                .orElseThrow(() -> new IllegalStateException("El gimnasio de la sesión no existe."));
        gimnasio.setNombreComercial(nombre);
        gimnasioRepository.saveAndFlush(gimnasio);
    }

    // Siempre la del gimnasio de la sesión, también para el superadmin (que ve todos los gimnasios).
    private java.util.Optional<ConfiguracionApp> delGimnasioActual() {
        return repository.findByGimnasioIdAndId(TenantContext.gimnasioActual(), CONFIG_ID);
    }

    private Map<String, Object> leerJson(String json) {
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (Exception e) {
            // Antes esto quedaba en total silencio: la config guardada (nombre del gym, logo)
            // se perdía sin dejar ningún rastro de por qué. Ahora al menos queda en el log.
            log.warn("No se pudo leer la configuracion guardada, se usan los valores por defecto: {}",
                    e.getMessage(), e);
            return new LinkedHashMap<>();
        }
    }

    private String escribirJson(Map<String, Object> configuracion) {
        try {
            return objectMapper.writeValueAsString(configuracion);
        } catch (Exception e) {
            throw new RuntimeException("No se pudo serializar la configuracion", e);
        }
    }
}
