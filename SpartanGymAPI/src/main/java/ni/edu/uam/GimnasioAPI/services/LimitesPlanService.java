package ni.edu.uam.GimnasioAPI.services;

import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.exceptions.LimiteDelPlanException;
import ni.edu.uam.GimnasioAPI.repositories.PlanPlataformaRepository;
import ni.edu.uam.GimnasioAPI.security.TenantContext;
import ni.edu.uam.GimnasioAPI.util.FechaNegocio;
import ni.edu.uam.GimnasioAPI.util.ModuloPlan;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;
import java.util.function.ToLongFunction;

/**
 * Lo que el plan del gimnasio de la sesión le deja crear. Se llama dentro de la transacción que crea:
 * el gimnasio queda bloqueado hasta que termine, y así el último lugar lo ocupa uno solo.
 *
 * <p>Solo frena lo nuevo. Si el plan baja y el gimnasio ya se pasó, no se borra ni se cierra nada.
 */
@Service
@RequiredArgsConstructor
public class LimitesPlanService {

    private final PlanPlataformaRepository planes;

    @Transactional(propagation = Propagation.MANDATORY)
    public void exigirLugarParaSucursal() {
        exigir(limites().sucursales(), planes::sucursales,
                "Tu plan incluye %s y ya llegaste a ese límite. Para abrir otra, pide que te lo amplíen.", "1 sucursal", "%d sucursales");
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void exigirLugarParaPersonal() {
        exigir(limites().personal(), planes::personal,
                "Tu plan incluye %s, contando administradores, y ya llegaste a ese límite. Desactiva a alguien o pide que te lo amplíen.",
                "1 lugar de personal", "%d lugares de personal");
    }

    /** Solo al registrar a alguien nuevo: una renovación nunca se rechaza por el plan. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void exigirLugarParaSocio(boolean seRegistraSolo) {
        exigir(limites().socios(), gimnasio -> planes.sociosConMembresia(gimnasio, FechaNegocio.hoy()),
                seRegistraSolo ? "Este gimnasio no puede recibir más cuentas por ahora. Consulta en recepción."
                        : "El plan incluye %s con membresía vigente y ya llegó a ese límite. Para registrar a otro, pide que te lo amplíen.",
                "1 socio", "%d socios");
    }

    @Transactional(readOnly = true)
    public boolean incluye(ModuloPlan modulo) {
        return planes.modulos(TenantContext.requireTenantId()).contains(modulo);
    }

    private PlanPlataformaRepository.Limites limites() {
        return planes.limites(TenantContext.requireTenantId());
    }

    private void exigir(Integer maximo, ToLongFunction<UUID> usados, String mensaje, String uno, String varios) {
        if (maximo == null) {
            return;
        }
        UUID gimnasioId = TenantContext.requireTenantId();
        planes.bloquearGimnasio(gimnasioId);
        if (usados.applyAsLong(gimnasioId) >= maximo) {
            throw new LimiteDelPlanException(mensaje.formatted(maximo == 1 ? uno : varios.formatted(maximo)));
        }
    }
}
