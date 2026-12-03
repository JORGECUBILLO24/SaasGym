package ni.edu.uam.GimnasioAPI.services;

import ni.edu.uam.GimnasioAPI.dto.SucursalRequest;
import ni.edu.uam.GimnasioAPI.models.Sucursal;
import ni.edu.uam.GimnasioAPI.repositories.SucursalRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SucursalServiceTest {

    @Mock private SucursalRepository repository;
    @InjectMocks private SucursalService service;

    @Test
    void crearSucursalPrincipalDesmarcaLaAnteriorAntesDeGuardarLaNueva() {
        Sucursal anterior = sucursal(UUID.randomUUID(), true);
        when(repository.findByPrincipalTrue()).thenReturn(Optional.of(anterior));
        when(repository.saveAndFlush(anterior)).thenReturn(anterior);
        when(repository.save(any(Sucursal.class))).thenAnswer(invocation -> invocation.getArgument(0));

        SucursalRequest request = new SucursalRequest();
        request.setPrincipal(true);
        Sucursal creada = service.crear(request);

        assertFalse(anterior.isPrincipal());
        assertTrue(creada.isPrincipal());
        InOrder orden = inOrder(repository);
        orden.verify(repository).saveAndFlush(anterior);
        orden.verify(repository).save(creada);
    }

    @Test
    void crearSinMarcarComoPrincipalLaDejaComoSecundaria() {
        when(repository.save(any(Sucursal.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Sucursal creada = service.crear(new SucursalRequest());

        assertFalse(creada.isPrincipal());
    }

    @Test
    void actualizarSucursalComoPrincipalDesmarcaLaAnterior() {
        UUID id = UUID.randomUUID();
        Sucursal actualizada = sucursal(id, false);
        Sucursal anterior = sucursal(UUID.randomUUID(), true);
        when(repository.findById(id)).thenReturn(Optional.of(actualizada));
        when(repository.findByPrincipalTrue()).thenReturn(Optional.of(anterior));
        when(repository.saveAndFlush(anterior)).thenReturn(anterior);
        when(repository.save(actualizada)).thenReturn(actualizada);

        SucursalRequest request = new SucursalRequest();
        request.setPrincipal(true);
        Sucursal resultado = service.actualizar(id, request);

        assertFalse(anterior.isPrincipal());
        assertTrue(resultado.isPrincipal());
        InOrder orden = inOrder(repository);
        orden.verify(repository).saveAndFlush(anterior);
        orden.verify(repository).save(actualizada);
    }

    @Test
    void actualizarSinCampoPrincipalConservaElValorExistente() {
        UUID id = UUID.randomUUID();
        Sucursal principal = sucursal(id, true);
        when(repository.findById(id)).thenReturn(Optional.of(principal));
        when(repository.save(principal)).thenReturn(principal);

        service.actualizar(id, new SucursalRequest());

        assertTrue(principal.isPrincipal());
        verify(repository, org.mockito.Mockito.never()).findByPrincipalTrue();
    }

    @Test
    void listarDisponiblesUsaElOrdenDePrincipalPrimero() {
        Sucursal principal = sucursal(UUID.randomUUID(), true);
        principal.setNombre("Central");
        Sucursal secundaria = sucursal(UUID.randomUUID(), false);
        secundaria.setNombre("Norte");
        when(repository.findByEstadoIgnoreCaseOrderByPrincipalDescNombreAsc("Operativa"))
                .thenReturn(java.util.List.of(principal, secundaria));

        var disponibles = service.listarDisponibles();

        assertEquals(principal.getId(), disponibles.get(0).id());
        assertEquals(secundaria.getId(), disponibles.get(1).id());
    }

    private Sucursal sucursal(UUID id, boolean principal) {
        Sucursal sucursal = new Sucursal();
        sucursal.setId(id);
        sucursal.setPrincipal(principal);
        return sucursal;
    }
}
