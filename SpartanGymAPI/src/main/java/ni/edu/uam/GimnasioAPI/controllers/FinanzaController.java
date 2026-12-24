package ni.edu.uam.GimnasioAPI.controllers;

import ni.edu.uam.GimnasioAPI.exceptions.*;
import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.dto.MovimientoFinancieroRequest;
import ni.edu.uam.GimnasioAPI.models.MovimientoFinanciero;
import ni.edu.uam.GimnasioAPI.repositories.MovimientoFinancieroRepository;
import ni.edu.uam.GimnasioAPI.repositories.SucursalRepository;
import ni.edu.uam.GimnasioAPI.dto.MovimientoFinancieroResponse;
import ni.edu.uam.GimnasioAPI.models.Pago;
import ni.edu.uam.GimnasioAPI.repositories.PagoRepository;
import ni.edu.uam.GimnasioAPI.services.ReporteService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

@RestController
@RequestMapping("/api/finanzas")
@RequiredArgsConstructor
public class FinanzaController {
    private final MovimientoFinancieroRepository repository;
    private final PagoRepository pagoRepository;
    private final SucursalRepository sucursalRepository;
    private final ni.edu.uam.GimnasioAPI.services.EnviosUnicos enviosUnicos;

    /** Movimientos y pagos de membresía confirmados: con la misma sucursal suman lo mismo que Reportes. */
    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<MovimientoFinancieroResponse>> listar(
            @RequestHeader(value = "X-Sucursal-Id", required = false) String sucursalHeader) {
        UUID sucursalId = ReporteService.sucursal(sucursalHeader);
        List<MovimientoFinanciero> movimientos = sucursalId == null ? repository.findAll() : repository.findBySucursal_Id(sucursalId);
        List<Pago> pagos = sucursalId == null ? pagoRepository.findConfirmados() : pagoRepository.findConfirmados(sucursalId);
        return ResponseEntity.ok(Stream.concat(
                        movimientos.stream().map(MovimientoFinancieroResponse::desde),
                        pagos.stream().map(MovimientoFinancieroResponse::desde))
                .sorted(Comparator.comparing(MovimientoFinancieroResponse::fechaTransaccion,
                        Comparator.nullsFirst(Comparator.naturalOrder())).reversed())
                .toList());
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Object> crear(
            @RequestBody MovimientoFinancieroRequest request, Authentication auth,
            @RequestHeader(value = "X-Sucursal-Id", required = false) String sucursalHeader) {
        // La sucursal elegida en la pantalla también es parte de lo que se envía.
        return enviosUnicos.unaVez(java.util.Arrays.asList(request, sucursalHeader),
                () -> anotar(request, auth, sucursalHeader));
    }

    private MovimientoFinanciero anotar(MovimientoFinancieroRequest request, Authentication auth, String sucursalHeader) {
        MovimientoFinanciero movimiento = new MovimientoFinanciero();
        movimiento.setConcepto(request.getConcepto());
        movimiento.setMonto(request.getMonto());
        movimiento.setTipo(request.getTipo());
        movimiento.setMetodo(request.getMetodo());
        movimiento.setCategoria(request.getCategoria());
        movimiento.setUsuario(auth == null ? "Administrador" : auth.getName());
        // Si se está viendo una sucursal, lo anotado es de ella: si no, desaparecería de la lista al guardarlo.
        UUID sucursalId = request.getSucursalId() != null ? request.getSucursalId() : ReporteService.sucursal(sucursalHeader);
        if (sucursalId != null) {
            movimiento.setSucursal(sucursalRepository.findById(sucursalId)
                    .orElseThrow(() -> new RecursoNoEncontradoException("Sucursal no encontrada")));
        }
        return repository.save(movimiento);
    }
}
