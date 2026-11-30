package ni.edu.uam.GimnasioAPI.security;

import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
@RequiredArgsConstructor
public class ClaveTemporalConfig implements WebMvcConfigurer {

    private final ClaveTemporalInterceptor claveTemporalInterceptor;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(claveTemporalInterceptor).addPathPatterns("/api/**");
    }
}
