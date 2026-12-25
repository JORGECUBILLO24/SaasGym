package ni.edu.uam.GimnasioAPI.dto;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public final class ImportacionDtos {

    private ImportacionDtos() {
    }

    /** Una línea del archivo, como venía. {@code vence}: 2026-12-31 o 31/12/2026. */
    public record FilaSocio(String nombres, String apellidos, String cedula, String correo, String telefono,
                            String sucursal, String plan, String vence) {
    }

    public record ImportarRequest(String archivo, List<FilaSocio> filas) {
    }

    /** @param fila la primera del archivo, sin contar los títulos, es la 1 */
    public record Problema(int fila, String motivo) {
    }

    /** @param aviso por qué no se podría importar aunque las filas estén bien, o null */
    public record Revision(int entran, int vencidas, int sinMembresia, List<Problema> problemas, String aviso) {
    }

    public record Importacion(UUID id, String archivo, int importados, String creadaPor, OffsetDateTime creadaEn,
                              OffsetDateTime invitadosEn, OffsetDateTime deshechaEn, boolean sePuedeDeshacer) {
    }
}
