package ni.edu.uam.GimnasioAPI.dto;

import java.time.LocalDate;
import java.util.List;

/** Horario del gimnasio: el general (uno solo) y los días especiales. Las horas van en 24 h, «06:00». */
public final class HorarioDtos {

    private HorarioDtos() {
    }

    /** Lo que arma el admin: días de la semana (LU..DO), horas y meses en que rige («2026-12»). */
    public record HorarioGeneralRequest(List<String> diasSemana, String apertura, String cierre, List<String> meses) {
    }

    public record HorarioGeneralResponse(List<String> diasSemana, String apertura, String cierre, List<String> meses) {
    }

    /**
     * Un día especial: cerrado, o abierto con otro horario. Sin horas y sin cerrar, el día sigue
     * el horario general y solo lleva la nota.
     */
    public record DiaEspecialRequest(Boolean cerrado, String apertura, String cierre, String nota) {
    }

    /**
     * Cómo queda un día del calendario.
     *
     * @param estado   ABIERTO, CERRADO o SIN_HORARIO (el mes no tiene horario y no hay día especial)
     * @param especial true si el admin le puso algo propio a ese día (cierre, horario o nota)
     */
    public record DiaHorario(LocalDate fecha, String estado, String apertura, String cierre, String nota, boolean especial) {
    }

    /** El horario general (null si no hay) y cómo queda cada día del rango pedido. */
    public record HorarioResponse(HorarioGeneralResponse general, List<DiaHorario> dias) {
    }
}
