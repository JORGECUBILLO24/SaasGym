package ni.edu.uam.GimnasioAPI.services;

import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.dto.PlanDtos.PlanResponse;
import ni.edu.uam.GimnasioAPI.dto.ProductoDtos.AjustesRequest;
import ni.edu.uam.GimnasioAPI.dto.ProductoDtos.AjustesResponse;
import ni.edu.uam.GimnasioAPI.dto.ProductoDtos.ContactoProducto;
import ni.edu.uam.GimnasioAPI.dto.ProductoDtos.PlanPublico;
import ni.edu.uam.GimnasioAPI.dto.ProductoDtos.PoliticaPublica;
import ni.edu.uam.GimnasioAPI.dto.ProductoDtos.ProductoResponse;
import ni.edu.uam.GimnasioAPI.dto.ProductoDtos.PromocionPublica;
import ni.edu.uam.GimnasioAPI.dto.PromocionDtos.PromocionResponse;
import ni.edu.uam.GimnasioAPI.exceptions.ReglaNegocioException;
import ni.edu.uam.GimnasioAPI.models.Usuario;
import ni.edu.uam.GimnasioAPI.repositories.PlanPlataformaRepository;
import ni.edu.uam.GimnasioAPI.repositories.ProductoRepository;
import ni.edu.uam.GimnasioAPI.repositories.PromocionRepository;
import ni.edu.uam.GimnasioAPI.util.Descuento;
import ni.edu.uam.GimnasioAPI.util.FechaNegocio;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;

/** Lo que ve cualquiera en la página principal: planes, promociones, contacto y política de reembolso. */
@Service
@RequiredArgsConstructor
public class ProductoService {

    /** El borrador trae [entre corchetes] lo que falta decidir. */
    private static final Pattern SIN_LLENAR = Pattern.compile("\\[[^\\]\\n]*\\]");

    private final ProductoRepository producto;
    private final PlanPlataformaRepository planes;
    private final PromocionRepository promociones;

    @Transactional(readOnly = true)
    public ProductoResponse publico() {
        LocalDate hoy = FechaNegocio.hoy();
        AjustesResponse ajustes = producto.ajustes();
        List<PromocionResponse> ofrecidas = promociones.listar(hoy).stream()
                .filter(promocion -> promocion.publica() && promocion.seOfrece(hoy)).toList();
        return new ProductoResponse(
                new ContactoProducto(ajustes.correo(), ajustes.whatsapp()),
                planes.listar().stream().filter(plan -> plan.activo() && plan.publico())
                        .map(plan -> publico(plan, ofrecidas)).toList(),
                ajustes.politicaPublicada() ? new PoliticaPublica(ajustes.politicaReembolso(), ajustes.politicaCambiadaEl()) : null);
    }

    private static PlanPublico publico(PlanResponse plan, List<PromocionResponse> ofrecidas) {
        PromocionPublica mejor = ofrecidas.stream()
                .filter(promocion -> promocion.planId() == null || promocion.planId().equals(plan.id()))
                .filter(promocion -> promocion.moneda() == null || promocion.moneda().equals(plan.moneda()))
                .map(promocion -> new PromocionPublica(promocion.nombre(), promocion.tipo(), promocion.valor(), promocion.meses(),
                        promocion.terminaEl(), conDescuento(plan.precio(), promocion)))
                .filter(promocion -> promocion.precio().compareTo(plan.precio()) < 0)
                .min(Comparator.comparing(PromocionPublica::precio)).orElse(null);
        return new PlanPublico(plan.id(), plan.nombre(), plan.descripcion(), plan.precio(), plan.moneda(), plan.maxSucursales(),
                plan.maxPersonal(), plan.maxSocios(), plan.modulos(), mejor);
    }

    private static BigDecimal conDescuento(BigDecimal precio, PromocionResponse promocion) {
        return precio.subtract(new Descuento(promocion.nombre(), promocion.tipo(), promocion.valor(), null).rebaja(precio));
    }

    @Transactional(readOnly = true)
    public AjustesResponse ajustes() {
        return producto.ajustes();
    }

    @Transactional
    public AjustesResponse guardar(AjustesRequest request, Usuario autor) {
        AjustesResponse antes = producto.ajustes();
        String politica = limpio(request.politicaReembolso());
        if (request.politicaPublicada()) {
            if (politica == null) {
                throw new ReglaNegocioException("Escribe la política de reembolso antes de publicarla.");
            }
            if (SIN_LLENAR.matcher(politica).find()) {
                throw new ReglaNegocioException("A la política le faltan datos: cambia todo lo que está [entre corchetes] antes de publicarla.");
            }
        }
        // La fecha que se enseña es la del texto, no la de guardar otra cosa.
        LocalDate cambiadaEl = politica == null ? null
                : Objects.equals(politica, antes.politicaReembolso()) ? antes.politicaCambiadaEl() : FechaNegocio.hoy();
        producto.guardar(limpio(request.correo()), limpio(request.whatsapp()), politica, request.politicaPublicada(), cambiadaEl,
                autor.getEmail(), FechaNegocio.instante());
        return producto.ajustes();
    }

    private static String limpio(String texto) {
        return texto == null || texto.isBlank() ? null : texto.strip();
    }
}
