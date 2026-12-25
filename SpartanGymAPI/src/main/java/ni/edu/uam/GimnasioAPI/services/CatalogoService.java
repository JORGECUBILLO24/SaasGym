package ni.edu.uam.GimnasioAPI.services;

import ni.edu.uam.GimnasioAPI.exceptions.*;
import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.models.Ejercicio;
import ni.edu.uam.GimnasioAPI.models.GrupoMuscular;
import ni.edu.uam.GimnasioAPI.repositories.EjercicioRepository;
import ni.edu.uam.GimnasioAPI.repositories.GrupoMuscularRepository;
import ni.edu.uam.GimnasioAPI.util.BusquedaTexto;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

@Service
@RequiredArgsConstructor
public class CatalogoService {

    private static final java.util.regex.Pattern ANIMACION_DE_LA_API =
            java.util.regex.Pattern.compile("^/animaciones/[0-9]{4}\\.webp$");

    private final GrupoMuscularRepository grupoMuscularRepository;
    private final EjercicioRepository ejercicioRepository;

    // Crear siempre es crear: si el cuerpo trae un id se descarta. Antes, mandar el id de un
    // registro existente hacia que save() lo sobrescribiera (y con el, las rutinas que lo usan).
    @Transactional
    public GrupoMuscular crearGrupoMuscular(GrupoMuscular datos) {
        if (datos == null || datos.getNombre() == null || datos.getNombre().isBlank()) {
            throw new ReglaNegocioException("Escribe el nombre del grupo muscular");
        }
        GrupoMuscular grupo = new GrupoMuscular();
        grupo.setNombre(datos.getNombre().trim());
        return grupoMuscularRepository.save(grupo);
    }

    public List<GrupoMuscular> obtenerTodosLosGrupos() {
        return grupoMuscularRepository.findAll();
    }

    @Transactional
    public Ejercicio crearEjercicio(Ejercicio ejercicio) {
        if (ejercicio == null || ejercicio.getNombre() == null || ejercicio.getNombre().isBlank()) {
            throw new ReglaNegocioException("Escribe el nombre del ejercicio");
        }
        if (ejercicio.getGrupoMuscular() == null || ejercicio.getGrupoMuscular().getId() == null) {
            throw new ReglaNegocioException("Elige el grupo muscular del ejercicio");
        }
        GrupoMuscular grupo = grupoMuscularRepository.findById(ejercicio.getGrupoMuscular().getId())
                .orElseThrow(() -> new RecursoNoEncontradoException("Grupo muscular no encontrado"));

        // Igual que con los grupos: un id en el cuerpo no puede convertir la creacion en una
        // edicion de un ejercicio de la biblioteca.
        ejercicio.setId(null);
        ejercicio.setNombre(ejercicio.getNombre().trim());
        if (ejercicio.getNombre().length() > 120) {
            throw new ReglaNegocioException("El nombre del ejercicio es demasiado largo");
        }
        if (ejercicio.getDescripcion() != null && ejercicio.getDescripcion().length() > 2000) {
            throw new ReglaNegocioException("La descripción del ejercicio es demasiado larga");
        }
        // La biblioteca la ven todos los gimnasios: la animación solo puede ser una de las que sirve
        // la API. Una URL de otro sitio se mostraría en la web y la app de todos (rastreo o una
        // imagen falsa con instrucciones engañosas).
        if (ejercicio.getGifUrl() != null && !ANIMACION_DE_LA_API.matcher(ejercicio.getGifUrl().trim()).matches()) {
            ejercicio.setGifUrl(null);
        }
        ejercicio.setGrupoMuscular(grupo);
        Ejercicio guardado = ejercicioRepository.save(ejercicio);
        olvidarBiblioteca();
        return guardado;
    }

    public List<Ejercicio> obtenerTodosLosEjercicios() {
        return biblioteca();
    }

    private record Biblioteca(List<Ejercicio> ejercicios, long hasta) {}

    private volatile Biblioteca enMemoria;

    @Value("${app.catalogo.segundos-en-memoria:600}")
    private long segundosEnMemoria;

    /** Es de todos los gimnasios. Se guarda unos minutos, y con otro servidor a la vez se pone al día solo. */
    private List<Ejercicio> biblioteca() {
        Biblioteca actual = enMemoria;
        if (actual != null && System.nanoTime() - actual.hasta() < 0) {
            return actual.ejercicios();
        }
        List<Ejercicio> leidos = List.copyOf(ejercicioRepository.findAll());
        enMemoria = new Biblioteca(leidos, System.nanoTime() + segundosEnMemoria * 1_000_000_000L);
        return leidos;
    }

    /** Al terminar de guardarse: antes, otra búsqueda volvería a leer la lista sin el nuevo. */
    private void olvidarBiblioteca() {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            enMemoria = null;
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                enMemoria = null;
            }
        });
    }

    /**
     * Búsqueda del entrenador en la biblioteca. Ignora tildes, mayúsculas y plurales simples,
     * busca en nombre, sinónimos (incluido el nombre en inglés), músculos y equipo, y ordena
     * primero lo que coincide en el nombre.
     */
    @Transactional(readOnly = true)
    public List<Ejercicio> buscarEjercicios(String consulta, Integer grupoMuscularId, String equipo,
                                            String dificultad, int limite) {
        List<String> terminos = BusquedaTexto.terminos(consulta);
        String equipoBuscado = BusquedaTexto.normalizar(equipo);
        String dificultadBuscada = BusquedaTexto.normalizar(dificultad);
        int tope = Math.max(1, Math.min(limite, 100));

        return biblioteca().stream()
                .filter(e -> grupoMuscularId == null
                        || (e.getGrupoMuscular() != null && grupoMuscularId.equals(e.getGrupoMuscular().getId())))
                .filter(e -> equipoBuscado.isEmpty() || equipoBuscado.equals(BusquedaTexto.normalizar(e.getEquipo())))
                .filter(e -> dificultadBuscada.isEmpty()
                        || dificultadBuscada.equals(BusquedaTexto.normalizar(e.getDificultad())))
                .map(e -> new Resultado(e, puntuar(e, terminos)))
                .filter(r -> terminos.isEmpty() || r.puntos() > 0)
                // Los que no tienen imagen van después. En empate, el nombre más corto, que suele ser la variante
                // base ("Press de banca con barra" antes que "... con agarre amplio en máquina Smith").
                .sorted(Comparator.comparing((Resultado r) -> r.ejercicio().getGifUrl() == null || r.ejercicio().getGifUrl().isBlank())
                        .thenComparing(Comparator.comparingInt(Resultado::puntos).reversed())
                        .thenComparingInt(r -> r.ejercicio().getNombre().length())
                        .thenComparing(r -> r.ejercicio().getNombre(), String.CASE_INSENSITIVE_ORDER))
                .limit(tope)
                .map(Resultado::ejercicio)
                .toList();
    }

    private int puntuar(Ejercicio e, List<String> terminos) {
        if (terminos.isEmpty()) {
            return 0;
        }
        String nombre = BusquedaTexto.normalizar(e.getNombre());
        String consulta = String.join(" ", terminos);
        if (nombre.equals(consulta)) {
            return 100;
        }
        if (nombre.startsWith(consulta)) {
            return 80;
        }
        if (BusquedaTexto.contieneTodos(nombre, terminos)) {
            return 60;
        }
        String alias = BusquedaTexto.normalizar(String.join(" ", lista(e.getAlias())));
        if (BusquedaTexto.contieneTodos(alias, terminos)) {
            return 40;
        }
        String resto = BusquedaTexto.normalizar(String.join(" ", Stream.concat(
                        Stream.of(nombre, alias, e.getMusculoPrincipal(), e.getEquipo(), e.getZona(),
                                e.getGrupoMuscular() == null ? null : e.getGrupoMuscular().getNombre()),
                        lista(e.getMusculosSecundarios()).stream())
                .filter(Objects::nonNull)
                .toList()));
        return BusquedaTexto.contieneTodos(resto, terminos) ? 20 : 0;
    }

    private static List<String> lista(List<String> valores) {
        return valores == null ? List.of() : valores;
    }

    private record Resultado(Ejercicio ejercicio, int puntos) {
    }
}
