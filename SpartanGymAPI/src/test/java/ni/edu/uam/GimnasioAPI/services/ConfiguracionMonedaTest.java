package ni.edu.uam.GimnasioAPI.services;

import ni.edu.uam.GimnasioAPI.exceptions.AccesoDenegadoException;
import ni.edu.uam.GimnasioAPI.models.Gimnasio;
import ni.edu.uam.GimnasioAPI.repositories.ConfiguracionAppRepository;
import ni.edu.uam.GimnasioAPI.repositories.GimnasioRepository;
import ni.edu.uam.GimnasioAPI.repositories.PagoRepository;
import ni.edu.uam.GimnasioAPI.repositories.VentaProductoRepository;
import ni.edu.uam.GimnasioAPI.security.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ConfiguracionMonedaTest {
    @Mock ConfiguracionAppRepository repository;
    @Mock GimnasioRepository gimnasioRepository;
    @Mock PagoRepository pagoRepository;
    @Mock VentaProductoRepository ventaProductoRepository;
    @Mock ObjectMapper objectMapper;
    @InjectMocks ConfiguracionAppService service;

    @AfterEach
    void limpiarTenant() {
        TenantContext.clear();
    }

    @Test
    void adminNoCambiaMonedaConPagos() {
        UUID gimnasioId = UUID.randomUUID();
        TenantContext.setTenant(gimnasioId);
        Gimnasio gimnasio = gimnasio(gimnasioId);
        when(repository.findByGimnasioIdAndId(gimnasioId, 1)).thenReturn(Optional.empty());
        when(gimnasioRepository.findById(gimnasioId)).thenReturn(Optional.of(gimnasio));
        when(pagoRepository.existsBy()).thenReturn(true);

        var auth = new UsernamePasswordAuthenticationToken(
                "admin@ejemplo.com", "token",
                List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));

        assertThrows(AccesoDenegadoException.class,
                () -> service.guardar(Map.of("currency", "USD"), auth));
        assertEquals("NIO", gimnasio.getMoneda());
    }

    @Test
    void superadminPuedeCambiarMonedaConPagos() throws Exception {
        UUID gimnasioId = UUID.randomUUID();
        TenantContext.setTenant(gimnasioId);
        Gimnasio gimnasio = gimnasio(gimnasioId);
        when(repository.findByGimnasioIdAndId(gimnasioId, 1)).thenReturn(Optional.empty());
        when(gimnasioRepository.findById(gimnasioId)).thenReturn(Optional.of(gimnasio));
        when(pagoRepository.existsBy()).thenReturn(true);
        when(objectMapper.writeValueAsString(org.mockito.ArgumentMatchers.any())).thenReturn("{}");

        var auth = new UsernamePasswordAuthenticationToken(
                "superadmin@ejemplo.com", "token",
                List.of(new SimpleGrantedAuthority("ROLE_SUPERADMIN")));

        Map<String, Object> result = service.guardar(Map.of("currency", "USD"), auth);

        assertEquals("USD", gimnasio.getMoneda());
        assertEquals("USD", result.get("currency"));
    }

    private Gimnasio gimnasio(UUID id) {
        Gimnasio gimnasio = new Gimnasio();
        gimnasio.setId(id);
        gimnasio.setMoneda("NIO");
        return gimnasio;
    }
}
