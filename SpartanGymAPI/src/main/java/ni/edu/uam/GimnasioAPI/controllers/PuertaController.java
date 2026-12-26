package ni.edu.uam.GimnasioAPI.controllers;

import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.services.ClaveAccesoService.Clave;
import ni.edu.uam.GimnasioAPI.services.PuertaService;
import ni.edu.uam.GimnasioAPI.services.PuertaService.DatosPuerta;
import ni.edu.uam.GimnasioAPI.services.PuertaService.EntradaPorPuerta;
import ni.edu.uam.GimnasioAPI.services.PuertaService.QrPuerta;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

/** Lo que usa un torniquete o una puerta. Entra con su clave (ClaveAccesoFilter). Ver docs/PUERTAS.md. */
@RestController
@RequestMapping("/api/puerta")
@RequiredArgsConstructor
public class PuertaController {

    private final PuertaService puertas;

    /** Para comprobar la clave al instalarla y para que la pantalla diga de qué gimnasio es. */
    @GetMapping("/estado")
    public DatosPuerta estado(@AuthenticationPrincipal Clave puerta) {
        return puertas.datos(puerta);
    }

    /** El QR que el socio escanea con su app. Dura poco y sirve una sola vez. */
    @PostMapping("/qr")
    public QrPuerta qr(@AuthenticationPrincipal Clave puerta) {
        return puertas.nuevoQr(puerta);
    }

    @GetMapping("/entrada")
    public EntradaPorPuerta entrada(@AuthenticationPrincipal Clave puerta, @RequestParam List<UUID> qr,
                                    @RequestParam(defaultValue = "0") int espera) {
        return puertas.esperarEntrada(puerta, qr, espera);
    }
}
