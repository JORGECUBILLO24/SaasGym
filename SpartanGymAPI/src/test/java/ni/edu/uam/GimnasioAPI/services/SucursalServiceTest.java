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
    @Mock private LimitesPlanService limitesPlan;
    @InjectMocks private SucursalService service;

    @Test
    void crearSucursalPrincipalDesmarcaLaAnteriorAntesDeGuardarLaNueva() {
        Sucursal anterior = sucursal(UUID.randomUUID(), true);
        when(repository.findByPrincipalTrue()).thenReturn(Optional.of(anterior));
        when(repository.saveAndFlush(anterior)).thenReturn(anterior);
        when(repository.save(any(Sucursal.class))).thenAnswer(invocation -> invocation.getArgument(0));

        SucursalRequest request = requestValido();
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

        Sucursal creada = service.crear(requestValido());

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

        SucursalRequest request = requestValido();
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

        service.actualizar(id, requestValido());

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

    @Test
    void marcarPrincipalDesmarcaLaAnteriorYMarcaLaElegida() {
        UUID id = UUID.randomUUID();
        Sucursal elegida = sucursal(id, false);
        Sucursal anterior = sucursal(UUID.randomUUID(), true);
        when(repository.findById(id)).thenReturn(Optional.of(elegida));
        when(repository.findByPrincipalTrue()).thenReturn(Optional.of(anterior));
        when(repository.save(elegida)).thenReturn(elegida);

        service.marcarPrincipal(id);

        assertFalse(anterior.isPrincipal());
        assertTrue(elegida.isPrincipal());
        InOrder orden = inOrder(repository);
        orden.verify(repository).saveAndFlush(anterior);
        orden.verify(repository).save(elegida);
    }

    @Test
    void noSePuedeQuitarLaMarcaDePrincipalSinElegirOtra() {
        UUID id = UUID.randomUUID();
        Sucursal principal = sucursal(id, true);
        when(repository.findById(id)).thenReturn(Optional.of(principal));
        SucursalRequest request = requestValido();
        request.setPrincipal(false);

        org.junit.jupiter.api.Assertions.assertThrows(
                ni.edu.uam.GimnasioAPI.exceptions.ReglaNegocioException.class,
                () -> service.actualizar(id, request));
        assertTrue(principal.isPrincipal());
        verify(repository, org.mockito.Mockito.never()).save(any(Sucursal.class));
    }

    @Test
    void noSePuedeEliminarLaSucursalPrincipal() {
        UUID id = UUID.randomUUID();
        when(repository.findById(id)).thenReturn(Optional.of(sucursal(id, true)));

        org.junit.jupiter.api.Assertions.assertThrows(
                ni.edu.uam.GimnasioAPI.exceptions.ConflictoException.class,
                () -> service.eliminar(id));
        verify(repository, org.mockito.Mockito.never()).delete(any(Sucursal.class));
    }

    @Test
    void eliminarUnaSecundariaLaBorra() {
        UUID id = UUID.randomUUID();
        Sucursal secundaria = sucursal(id, false);
        when(repository.findById(id)).thenReturn(Optional.of(secundaria));

        service.eliminar(id);

        verify(repository).delete(secundaria);
    }

    @Test
    void elHorarioYLosDiasSeGuardanNormalizados() {
        when(repository.save(any(Sucursal.class))).thenAnswer(inv -> inv.getArgument(0));
        SucursalRequest request = requestValido();
        request.setHorarioApertura("6:30 am");
        request.setHorarioCierre("22:00");
        request.setDiasAtencion(java.util.List.of("sa", "LU", "MI", "LU"));

        Sucursal creada = service.crear(request);

        org.junit.jupiter.api.Assertions.assertEquals("06:30 AM", creada.getHorarioApertura());
        org.junit.jupiter.api.Assertions.assertEquals("10:00 PM", creada.getHorarioCierre());
        org.junit.jupiter.api.Assertions.assertEquals("LU,MI,SA", creada.getDiasAtencion());
    }

    @Test
    void sinDiasAbreTodaLaSemanaYAlEditarSinDiasConservaLosQueTenia() {
        when(repository.save(any(Sucursal.class))).thenAnswer(inv -> inv.getArgument(0));
        org.junit.jupiter.api.Assertions.assertEquals("LU,MA,MI,JU,VI,SA,DO", service.crear(requestValido()).getDiasAtencion());

        UUID id = UUID.randomUUID();
        Sucursal existente = sucursal(id, false);
        existente.setDiasAtencion("LU,MA");
        when(repository.findById(id)).thenReturn(Optional.of(existente));
        org.junit.jupiter.api.Assertions.assertEquals("LU,MA", service.actualizar(id, requestValido()).getDiasAtencion());
    }

    @Test
    void rechazaHorasEscritasMalDiasInvalidosOSinDias() {
        var regla = ni.edu.uam.GimnasioAPI.exceptions.ReglaNegocioException.class;
        SucursalRequest horaMala = requestValido();
        horaMala.setHorarioApertura("a las seis");
        org.junit.jupiter.api.Assertions.assertThrows(regla, () -> service.crear(horaMala));

        SucursalRequest misma = requestValido();
        misma.setHorarioCierre("06:00 AM");
        org.junit.jupiter.api.Assertions.assertThrows(regla, () -> service.crear(misma));

        SucursalRequest diaMalo = requestValido();
        diaMalo.setDiasAtencion(java.util.List.of("LUNES"));
        org.junit.jupiter.api.Assertions.assertThrows(regla, () -> service.crear(diaMalo));

        SucursalRequest sinDias = requestValido();
        sinDias.setDiasAtencion(java.util.List.of());
        org.junit.jupiter.api.Assertions.assertThrows(regla, () -> service.crear(sinDias));
        verify(repository, org.mockito.Mockito.never()).save(any(Sucursal.class));
    }

    private static SucursalRequest requestValido() {
        SucursalRequest request = new SucursalRequest();
        request.setHorarioApertura("06:00 AM");
        request.setHorarioCierre("10:00 PM");
        return request;
    }

    private Sucursal sucursal(UUID id, boolean principal) {
        Sucursal sucursal = new Sucursal();
        sucursal.setId(id);
        sucursal.setPrincipal(principal);
        return sucursal;
    }
}
