package ni.edu.uam.GimnasioAPI.services;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ni.edu.uam.GimnasioAPI.exceptions.ConflictoException;
import ni.edu.uam.GimnasioAPI.models.ConfiguracionApp;
import ni.edu.uam.GimnasioAPI.models.Gimnasio;
import ni.edu.uam.GimnasioAPI.repositories.ConfiguracionAppRepository;
import ni.edu.uam.GimnasioAPI.repositories.GimnasioRepository;
import ni.edu.uam.GimnasioAPI.security.CambiosDePeticion;
import ni.edu.uam.GimnasioAPI.security.TenantContext;
import ni.edu.uam.GimnasioAPI.repositories.PagoRepository;
import ni.edu.uam.GimnasioAPI.repositories.VentaProductoRepository;
import ni.edu.uam.GimnasioAPI.exceptions.AccesoDenegadoException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class ConfiguracionAppService {

    private static final int CONFIG_ID = 1;

    private final ConfiguracionAppRepository repository;
    private final GimnasioRepository gimnasioRepository;
    private final ObjectMapper objectMapper;
    private final PagoRepository pagoRepository;
    private final VentaProductoRepository ventaProductoRepository;

    @Transactional(readOnly = true)
    public Map<String, Object> obtener() {
        Map<String, Object> config = delGimnasioActual()
                .map(ConfiguracionApp::getConfiguracionJson)
                .map(this::leerJson)
                .orElseGet(LinkedHashMap::new);
        gimnasioRepository.findById(TenantContext.gimnasioActual())
                .ifPresent(gimnasio -> config.put("currency",
                        gimnasio.getMoneda() == null ? "NIO" : gimnasio.getMoneda()));
        config.put("currencyLocked", hayPagosOVentas());
        return config;
    }

    /** Basta con encontrar uno: contarlos todos en cada pantalla recorría la tabla entera. */
    private boolean hayPagosOVentas() {
        return pagoRepository.existsBy() || ventaProductoRepository.existsBy();
    }

    @Transactional(readOnly = true)
    public String monedaActual() {
        Object moneda = obtener().get("currency");
        return "USD".equals(String.valueOf(moneda).toUpperCase()) ? "USD" : "NIO";
    }

    @Transactional
    public Map<String, Object> guardar(Map<String, Object> configuracion) {
        return guardar(configuracion, null);
    }

    @Transactional
    public Map<String, Object> guardar(Map<String, Object> configuracion, Authentication auth) {
        Map<String, Object> normalizada = configuracion == null
                ? new LinkedHashMap<>()
                : new LinkedHashMap<>(configuracion);
        UUID gimnasioId = TenantContext.gimnasioActual();
        Map<String, Object> actual = obtener();
        Object monedaNueva = normalizada.get("currency");
        Object monedaActual = actual.get("currency");
        if (monedaNueva instanceof String nueva && !Objects.equals(nueva, monedaActual)) {
            boolean superadmin = auth != null && auth.getAuthorities().stream()
                    .anyMatch(a -> "ROLE_SUPERADMIN".equals(a.getAuthority()));
            if (!superadmin && hayPagosOVentas()) {
                throw new AccesoDenegadoException(
                        "La moneda ya no puede cambiarse porque existen pagos o ventas registradas.");
            }
            Gimnasio gimnasio = gimnasioRepository.findById(gimnasioId)
                    .orElseThrow(() -> new IllegalStateException("El gimnasio de la sesión no existe."));
            gimnasio.setMoneda(nueva);
            gimnasioRepository.save(gimnasio);
        }
        if (normalizada.get("gymName") instanceof String nombre) {
            normalizada.put("gymName", nombre.trim());
            if (!Objects.equals(nombre.trim(), obtener().get("gymName"))) {
                renombrarGimnasio(gimnasioId, nombre.trim());
            }
        }
        anotarCambios(actual, normalizada);
        repository.guardarDelGimnasio(gimnasioId, CONFIG_ID, escribirJson(normalizada));
        return normalizada;
    }

    /** De una imagen o una lista solo se dice que cambió. */
    private static void anotarCambios(Map<String, Object> antes, Map<String, Object> ahora) {
        Set<String> claves = new TreeSet<>(antes.keySet());
        claves.addAll(ahora.keySet());
        claves.remove("currencyLocked");
        for (String clave : claves) {
            Object viejo = antes.get(clave);
            Object nuevo = ahora.get(clave);
            String a = paraHistorial(viejo);
            String b = paraHistorial(nuevo);
            if (Objects.equals(a, b) && a != null && !Objects.equals(viejo, nuevo) && a.startsWith("(")) {
                CambiosDePeticion.anotar(clave, a, a + " nueva");
            } else {
                CambiosDePeticion.anotar(clave, a, b);
            }
        }
    }

    private static String paraHistorial(Object valor) {
        if (valor == null || valor.toString().isEmpty()) {
            return null;
        }
        if (valor instanceof Map || valor instanceof java.util.Collection) {
            return "(lista)";
        }
        return valor.toString().startsWith("data:") ? "(imagen)" : valor.toString();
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

    private java.util.Optional<ConfiguracionApp> delGimnasioActual() {
        return repository.findByGimnasioIdAndId(TenantContext.gimnasioActual(), CONFIG_ID);
    }

    private Map<String, Object> leerJson(String json) {
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (Exception e) {
            // Antes esto quedaba en total silencio: la config guardada (nombre del gym, logo)
            // se perdía sin dejar ningún rastro de por qué. Ahora al menos queda en el log.
            log.warn("No se pudo leer la configuración guardada, se usan los valores por defecto: {}",
                    e.getMessage(), e);
            return new LinkedHashMap<>();
        }
    }

    private String escribirJson(Map<String, Object> configuracion) {
        try {
            return objectMapper.writeValueAsString(configuracion);
        } catch (Exception e) {
            throw new RuntimeException("No se pudo serializar la configuración", e);
        }
    }
}
