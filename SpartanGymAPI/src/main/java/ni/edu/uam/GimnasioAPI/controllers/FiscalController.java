package ni.edu.uam.GimnasioAPI.controllers;

import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.dto.AnularRequest;
import ni.edu.uam.GimnasioAPI.dto.FiscalDtos.*;
import ni.edu.uam.GimnasioAPI.services.FacturaFiscalService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/fiscal")
@RequiredArgsConstructor
public class FiscalController {

    private final FacturaFiscalService fiscal;

    @GetMapping("/datos")
    @PreAuthorize("hasRole('ADMIN')")
    public Facturacion facturacion() {
        return fiscal.facturacion();
    }

    @PutMapping("/datos")
    @PreAuthorize("hasRole('ADMIN')")
    public Facturacion guardarDatos(@RequestBody DatosFiscalesRequest datos) {
        return fiscal.guardarDatos(datos);
    }

    @PutMapping("/series/{sucursalId}")
    @PreAuthorize("hasRole('ADMIN')")
    public Facturacion guardarSerie(@PathVariable UUID sucursalId, @RequestBody SerieRequest datos) {
        return fiscal.guardarSerie(sucursalId, datos);
    }

    /** Para no enseñar el botón de facturar donde no se usa. */
    @GetMapping("/activa")
    @PreAuthorize("hasAnyRole('ADMIN', 'RECEPCIONISTA')")
    public Map<String, Boolean> activa() {
        return Map.of("activa", fiscal.activa());
    }

    @GetMapping("/cobro")
    @PreAuthorize("hasAnyRole('ADMIN', 'RECEPCIONISTA')")
    public CobroPorFacturar cobro(@RequestParam(required = false) UUID pagoId, @RequestParam(required = false) UUID ventaId) {
        return fiscal.revisar(pagoId, ventaId);
    }

    @GetMapping("/facturas")
    @PreAuthorize("hasAnyRole('ADMIN', 'RECEPCIONISTA')")
    public List<Factura> listar(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
                                @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta) {
        return fiscal.listar(desde, hasta);
    }

    @GetMapping("/facturas/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'RECEPCIONISTA')")
    public Factura ver(@PathVariable UUID id) {
        return fiscal.ver(id);
    }

    @PostMapping("/facturas")
    @PreAuthorize("hasAnyRole('ADMIN', 'RECEPCIONISTA')")
    public Factura emitir(@RequestBody EmitirRequest datos) {
        return fiscal.emitir(datos);
    }

    @PostMapping("/facturas/{id}/anular")
    @PreAuthorize("hasRole('ADMIN')")
    public Factura anular(@PathVariable UUID id, @RequestBody AnularRequest datos) {
        return fiscal.anular(id, datos.motivo());
    }
}
