package ni.edu.uam.GimnasioAPI.controllers;

import ni.edu.uam.GimnasioAPI.exceptions.RespuestaError;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Lo que manda mal el CLIENTE es un 4xx, no un 500. Antes un cuerpo con UTF-8 inválido o un
 * JSON roto llegaba al manejador genérico y respondía "Error interno": en los logs parecía un
 * bug del servidor y el cliente no sabía que el problema era su petición.
 */
class ErroresDelClienteTest {

    @RestController
    static class Prueba {
        @PostMapping("/api/prueba")
        Map<String, String> recibir(@RequestBody Map<String, String> cuerpo) {
            return cuerpo;
        }

        @GetMapping("/api/prueba/{id}")
        String porId(@PathVariable UUID id) {
            return id.toString();
        }

        @GetMapping("/api/prueba-param")
        String conParametro(@RequestParam int pagina) {
            return String.valueOf(pagina);
        }
    }

    private MockMvc mvc;

    @BeforeEach
    void preparar() {
        GlobalExceptionHandler manejador = new GlobalExceptionHandler(new RespuestaError(JsonMapper.builder().build()));
        mvc = MockMvcBuilders.standaloneSetup(new Prueba()).setControllerAdvice(manejador).build();
    }

    @Test
    void cuerpoConUtf8Invalido_es400() throws Exception {
        // "Martínez" codificado en Latin-1: 0xED no es UTF-8 válido.
        byte[] latin1 = "{\"apellidos\":\"Martínez\"}".getBytes(StandardCharsets.ISO_8859_1);
        mvc.perform(post("/api/prueba").contentType(MediaType.APPLICATION_JSON).content(latin1)
                        .header("Accept", "application/problem+json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("SOLICITUD_INVALIDA"))
                .andExpect(jsonPath("$.detail").value("El cuerpo de la solicitud no es un JSON válido en UTF-8."));
    }

    @Test
    void jsonRoto_es400() throws Exception {
        mvc.perform(post("/api/prueba").contentType(MediaType.APPLICATION_JSON).content("{\"nombre\": "))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("El cuerpo de la solicitud no es un JSON válido en UTF-8."));
    }

    @Test
    void cuerpoVacio_es400() throws Exception {
        mvc.perform(post("/api/prueba").contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest());
    }

    @Test
    void uuidInvalidoEnLaRuta_es400() throws Exception {
        mvc.perform(get("/api/prueba/no-es-un-uuid"))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("El valor de «id» no es válido."));
    }

    @Test
    void parametroObligatorioFaltante_es400() throws Exception {
        mvc.perform(get("/api/prueba-param"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void metodoNoPermitido_es405() throws Exception {
        mvc.perform(put("/api/prueba").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isMethodNotAllowed());
    }

    @Test
    void tipoDeContenidoNoSoportado_es415() throws Exception {
        mvc.perform(post("/api/prueba").contentType(MediaType.TEXT_PLAIN).content("hola"))
                .andExpect(status().isUnsupportedMediaType());
    }

    @Test
    void loQueEscribeElClienteNoPuedeInventarLineasDeLog() {
        String limpio = GlobalExceptionHandler.paraLog("abc\r\n2026-12-19 ERROR falso");
        org.assertj.core.api.Assertions.assertThat(limpio).doesNotContain("\r", "\n").startsWith("abc__");
        org.assertj.core.api.Assertions.assertThat(GlobalExceptionHandler.paraLog("x".repeat(500))).hasSize(201);
        org.assertj.core.api.Assertions.assertThat(GlobalExceptionHandler.paraLog(null)).isEqualTo("null");
    }
}
