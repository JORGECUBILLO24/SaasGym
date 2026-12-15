package ni.edu.uam.GimnasioAPI.services;

import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.models.Gimnasio;
import ni.edu.uam.GimnasioAPI.repositories.GimnasioRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.net.URI;
import java.util.Map;
import java.util.UUID;

/**
 * HU-03: cuando administración crea una cuenta con contraseña temporal, el dueño de la cuenta
 * recibe por correo su usuario, el slug del gimnasio y esa contraseña. El correo sale recién
 * cuando la transacción que creó la cuenta se confirma: si el alta falla, no llega nada.
 */
@Component
@RequiredArgsConstructor
public class AvisoCredenciales {

    private static final Map<String, String> ROL_VISIBLE = Map.of(
            "ROLE_ADMIN", "administración",
            "ROLE_RECEPCIONISTA", "recepción",
            "ROLE_ENTRENADOR", "entrenador"
    );

    private final NotificacionService notificacionService;
    private final GimnasioRepository gimnasioRepository;

    // La web vive en el mismo dominio que la página de restablecer contraseña.
    @Value("${app.web.reset-password-url:http://localhost:5173/restablecer-contrasena}")
    private String urlRestablecer;

    public void enviarAlConfirmar(UUID gimnasioId, String correo, String nombre, String rol, String passwordTemporal) {
        String slug = gimnasioRepository.findById(gimnasioId).map(Gimnasio::getSlug).orElse("");
        String rolVisible = ROL_VISIBLE.getOrDefault(rol, "personal");
        String enlaceLogin = enlaceLogin(slug);
        Runnable envio = () -> notificacionService.enviarCorreoCredenciales(
                gimnasioId, correo, nombre, rolVisible, slug, passwordTemporal, enlaceLogin);

        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    envio.run();
                }
            });
        } else {
            envio.run();
        }
    }

    String enlaceLogin() {
        try {
            return URI.create(urlRestablecer).resolve("/login").toString();
        } catch (IllegalArgumentException e) {
            return "/login";
        }
    }

    /** Con el gimnasio precargado: el personal nuevo solía equivocarse al escribir el código. */
    String enlaceLogin(String slug) {
        String base = enlaceLogin();
        if (slug == null || slug.isBlank()) {
            return base;
        }
        return base + "?gimnasio=" + java.net.URLEncoder.encode(slug.trim(), java.nio.charset.StandardCharsets.UTF_8);
    }
}
