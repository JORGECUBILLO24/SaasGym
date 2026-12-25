package ni.edu.uam.GimnasioAPI.services;

import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.exceptions.ConflictoException;
import ni.edu.uam.GimnasioAPI.exceptions.RecursoNoEncontradoException;
import ni.edu.uam.GimnasioAPI.exceptions.ReglaNegocioException;
import ni.edu.uam.GimnasioAPI.models.MembresiaSocio;
import ni.edu.uam.GimnasioAPI.models.Socio;
import ni.edu.uam.GimnasioAPI.repositories.MembresiaSocioRepository;
import ni.edu.uam.GimnasioAPI.repositories.SocioRepository;
import ni.edu.uam.GimnasioAPI.security.Actor;
import ni.edu.uam.GimnasioAPI.util.FechaNegocio;
import ni.edu.uam.GimnasioAPI.util.ValidacionCuenta;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

/**
 * Detiene la membresía de quien se va de viaje o se lesiona. La fecha en que vence se corre al congelar, así
 * termina sola al llegar el día; si vuelve antes, se le quitan los días que no usó.
 */
@Service
@RequiredArgsConstructor
public class CongelacionService {

    static final int MAXIMO_DIAS = 180;

    private final SocioRepository socioRepository;
    private final MembresiaSocioRepository membresiaRepository;
    private final JdbcTemplate jdbc;

    /** @param hasta el último día que no viene */
    @Transactional
    public void congelar(UUID socioId, LocalDate hasta, String motivo) {
        LocalDate hoy = FechaNegocio.hoy();
        Socio socio = bloquear(socioId);
        if (hasta == null || hasta.isBefore(hoy)) {
            throw new ReglaNegocioException("Elige hasta qué día se congela, de hoy en adelante.");
        }
        int dias = (int) ChronoUnit.DAYS.between(hoy, hasta) + 1;
        if (dias > MAXIMO_DIAS) {
            throw new ReglaNegocioException("Se puede congelar hasta " + MAXIMO_DIAS + " días.");
        }
        if (socio.congeladoEl(hoy)) {
            throw new ConflictoException("Esta membresía ya está congelada. Reanúdala antes de cambiar la fecha.");
        }
        MembresiaSocio activa = membresiaRepository.findBySocioUsuarioIdAndEstado(socioId, "Activa")
                .filter(membresia -> !membresia.getFechaVencimiento().isBefore(hoy))
                .orElseThrow(() -> new ReglaNegocioException("Solo se congela una membresía vigente."));

        correr(activa, dias);
        socio.setCongeladoDesde(hoy);
        socio.setCongeladoHasta(hasta);
        socioRepository.saveAndFlush(socio);
        jdbc.update("INSERT INTO congelaciones (gimnasio_id, socio_id, membresia_id, desde, hasta, dias, motivo, creada_por) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                socio.getGimnasioId(), socioId, activa.getId(), hoy, hasta, dias, ValidacionCuenta.opcional(motivo, "motivo", 200), Actor.correo());
        jdbc.update("DELETE FROM clase_reservas WHERE socio_id = ? AND fecha BETWEEN ? AND ? AND asistio IS NULL", socioId, hoy, hasta);
    }

    @Transactional
    public void reanudar(UUID socioId) {
        LocalDate hoy = FechaNegocio.hoy();
        Socio socio = bloquear(socioId);
        if (!socio.congeladoEl(hoy)) {
            throw new ConflictoException("Esta membresía no está congelada.");
        }
        int sinUsar = (int) ChronoUnit.DAYS.between(hoy, socio.getCongeladoHasta()) + 1;
        membresiaRepository.findBySocioUsuarioIdAndEstado(socioId, "Activa").ifPresent(activa -> correr(activa, -sinUsar));
        jdbc.update("""
                UPDATE congelaciones SET hasta = ?, dias = greatest(0, dias - ?), reanudada_en = now(), reanudada_por = ?
                 WHERE id = (SELECT id FROM congelaciones WHERE socio_id = ? AND hasta = ? AND reanudada_en IS NULL ORDER BY creada_en DESC LIMIT 1)
                """, hoy.minusDays(1), sinUsar, Actor.correo(), socioId, socio.getCongeladoHasta());
        socio.setCongeladoDesde(null);
        socio.setCongeladoHasta(null);
        socioRepository.save(socio);
    }

    /** Los días congelados de una membresía anulada pasan a la que vuelve. */
    int pasarA(UUID anulada, UUID laQueVuelve) {
        Integer dias = jdbc.queryForObject("SELECT coalesce(sum(dias), 0) FROM congelaciones WHERE membresia_id = ?", Integer.class, anulada);
        jdbc.update("UPDATE congelaciones SET membresia_id = ? WHERE membresia_id = ?", laQueVuelve, anulada);
        return dias == null ? 0 : dias;
    }

    /** Mueve el vencimiento, y con él la renovación que ya esté pagada. */
    private void correr(MembresiaSocio activa, int dias) {
        activa.setFechaVencimiento(activa.getFechaVencimiento().plusDays(dias));
        membresiaRepository.save(activa);
        membresiaRepository.findFirstBySocioUsuarioIdAndEstado(activa.getSocio().getUsuarioId(), "Programada").ifPresent(programada -> {
            programada.setFechaInicio(programada.getFechaInicio().plusDays(dias));
            programada.setFechaVencimiento(programada.getFechaVencimiento().plusDays(dias));
            membresiaRepository.save(programada);
        });
    }

    /** Dos clics a la vez no corren la fecha dos veces. */
    private Socio bloquear(UUID socioId) {
        return socioRepository.findByIdForUpdate(socioId)
                .orElseThrow(() -> new RecursoNoEncontradoException("Socio no encontrado"));
    }
}
