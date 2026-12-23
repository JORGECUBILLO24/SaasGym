package ni.edu.uam.GimnasioAPI.services;

import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.dto.GimnasioPublicoResponse;
import ni.edu.uam.GimnasioAPI.dto.PaginaGimnasioDto.Editable;
import ni.edu.uam.GimnasioAPI.dto.PaginaGimnasioDto.Foto;
import ni.edu.uam.GimnasioAPI.dto.PaginaGimnasioDto.Pagina;
import ni.edu.uam.GimnasioAPI.models.Gimnasio;
import ni.edu.uam.GimnasioAPI.repositories.GimnasioRepository;
import ni.edu.uam.GimnasioAPI.repositories.PaginaGimnasioRepository;
import ni.edu.uam.GimnasioAPI.security.TenantContext;
import ni.edu.uam.GimnasioAPI.util.ValidadorPagina;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Guarda y lee lo que un gimnasio cambió de su página. El gimnasio es siempre el de TenantContext. */
@Service
@RequiredArgsConstructor
public class PaginaGimnasioService {

    private final PaginaGimnasioRepository repository;
    private final GimnasioRepository gimnasioRepository;
    private final GimnasioPublicoService publico;
    private final ObjectMapper objectMapper;

    @Transactional(readOnly = true)
    public Editable obtener() {
        UUID gimnasioId = TenantContext.requireTenantId();
        String slug = gimnasioRepository.findById(gimnasioId).map(Gimnasio::getSlug).orElse("");
        return new Editable(slug, completa(gimnasioId).orElse(null), publico.planesConId(), publico.horario(), publico.sucursales());
    }

    @Transactional
    public void publicar(Pagina pedida) {
        Pagina pagina = ValidadorPagina.validar(pedida);
        List<Integer> suyos = publico.planesConId().stream().map(plan -> plan.id()).toList();
        List<Integer> ocultos = pagina.planesOcultos().stream().filter(suyos::contains).toList();
        // El texto guarda los nombres de las fotos, sin las imágenes.
        Pagina contenido = new Pagina(pagina.estilo(), pagina.titulo(), pagina.descripcion(), pagina.whatsapp(),
                pagina.facebook(), pagina.instagram(), pagina.mapa(), pagina.mostrar(), ocultos,
                pagina.fotoPrincipal() == null ? null : "", pagina.galeria().stream().map(foto -> new Foto(foto.nombre(), "")).toList());
        GimnasioPublicoResponse.Fotos fotos = new GimnasioPublicoResponse.Fotos(
                pagina.fotoPrincipal(), pagina.galeria().stream().map(Foto::imagen).toList());
        repository.guardarDelGimnasio(TenantContext.requireTenantId(),
                objectMapper.writeValueAsString(contenido), objectMapper.writeValueAsString(fotos));
    }

    private Optional<Pagina> completa(UUID gimnasioId) {
        return repository.contenidoDe(gimnasioId).map(json -> objectMapper.readValue(json, Pagina.class)).map(texto -> {
            GimnasioPublicoResponse.Fotos fotos = repository.fotosDe(gimnasioId)
                    .map(json -> objectMapper.readValue(json, GimnasioPublicoResponse.Fotos.class))
                    .orElseGet(() -> new GimnasioPublicoResponse.Fotos(null, List.of()));
            List<Foto> galeria = new ArrayList<>();
            for (int i = 0; i < Math.min(texto.galeria().size(), fotos.galeria().size()); i++) {
                galeria.add(new Foto(texto.galeria().get(i).nombre(), fotos.galeria().get(i)));
            }
            return new Pagina(texto.estilo(), texto.titulo(), texto.descripcion(), texto.whatsapp(), texto.facebook(),
                    texto.instagram(), texto.mapa(), texto.mostrar(), texto.planesOcultos(), fotos.principal(), galeria);
        });
    }
}
