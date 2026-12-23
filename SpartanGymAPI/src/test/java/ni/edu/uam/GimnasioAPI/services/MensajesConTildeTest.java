package ni.edu.uam.GimnasioAPI.services;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Los textos que ve una persona van con tilde. «Sin membresia» no está en la lista a propósito: la
 * web lo compara como valor.
 */
class MensajesConTildeTest {

    private static final List<String> SIN_TILDE = List.of(
            "lo genero otra persona", "Esperando validacion", "app movil", "socio esta desactivada",
            "por administracion", "inscritos historicamente", "de membresias vencidas", "\"Metodo\"",
            "cada linea", "la configuracion", "QR invalido en", "QR invalida en");

    @Test
    void losMensajesDeLaApiLlevanTildes() throws IOException {
        StringBuilder fuentes = new StringBuilder();
        try (Stream<Path> archivos = Files.walk(Path.of("src/main/java"))) {
            for (Path archivo : archivos.filter(ruta -> ruta.toString().endsWith(".java")).toList()) {
                fuentes.append(Files.readString(archivo, StandardCharsets.UTF_8));
            }
        }

        assertThat(SIN_TILDE).noneMatch(fragmento -> fuentes.indexOf(fragmento) >= 0);
    }
}
