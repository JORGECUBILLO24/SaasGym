package ni.edu.uam.GimnasioAPI.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public final class CajaDtos {

    private CajaDtos() {
    }

    /** devuelto: lo anulado hoy que ya había entrado en un cierre anterior. */
    public record MetodoCaja(String metodo, BigDecimal ingresos, BigDecimal gastos, BigDecimal devuelto, BigDecimal neto) {}

    /** Lo que entró desde el último cierre. */
    public record CajaAbierta(UUID sucursalId, String sucursal, OffsetDateTime desde, long registros,
                              List<MetodoCaja> metodos, BigDecimal neto, BigDecimal efectivo) {}

    /** metodos va null en la lista: solo se calcula al abrir uno. */
    public record CierreCaja(UUID id, UUID sucursalId, String sucursal, OffsetDateTime desde, OffsetDateTime hasta,
                             BigDecimal fondo, BigDecimal neto, BigDecimal esperado, BigDecimal contado,
                             BigDecimal diferencia, String nota, String cerradoPor, List<MetodoCaja> metodos) {}

    public record CerrarCajaRequest(UUID sucursalId, BigDecimal fondo, BigDecimal contado, String nota) {}
}
