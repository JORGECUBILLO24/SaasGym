package ni.edu.uam.GimnasioAPI.security;

import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
@RequiredArgsConstructor
public class ClaveTemporalConfig implements WebMvcConfigurer {

    private final ClaveTemporalInterceptor claveTemporalInterceptor;
    private final PermisoInterceptor permisoInterceptor;
    private final ModuloPlanInterceptor moduloPlanInterceptor;
    private final HistorialInterceptor historialInterceptor;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        // El primero termina el último: anota cuando ya se sabe si el cambio se hizo.
        registry.addInterceptor(historialInterceptor).addPathPatterns("/api/**");
        registry.addInterceptor(claveTemporalInterceptor).addPathPatterns("/api/**");
        registry.addInterceptor(permisoInterceptor).addPathPatterns("/api/**");
        registry.addInterceptor(moduloPlanInterceptor).addPathPatterns("/api/**");
    }
}
