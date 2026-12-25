package ni.edu.uam.GimnasioAPI.security;

import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.exceptions.RespuestaError;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.authorization.AuthenticatedAuthorizationManager;
import org.springframework.security.authorization.AuthorityAuthorizationManager;
import org.springframework.security.authorization.AuthorizationManagers;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthFilter;
    private final TenantContextFilter tenantContextFilter;
    private final ClaveAccesoFilter claveAccesoFilter;
    private final UserDetailsService userDetailsService;
    private final RespuestaError respuestaError;

    // Origenes permitidos para CORS. En local: el web en 5173. En produccion se
    // configura con la variable APP_CORS_ORIGINS (lista separada por comas).
    @Value("${app.cors.allowed-origins:http://localhost:5173,http://127.0.0.1:5173}")
    private String allowedOrigins;

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.OPTIONS, "/api/**").permitAll()
                        .requestMatchers("/api/auth/**").permitAll()
                        .requestMatchers("/error").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/sucursales/disponibles").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/configuracion").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/gimnasio-publico", "/api/gimnasio-publico/fotos").permitAll()
                        // Health check de Render: sin sesión ni gimnasio, solo dice que la API está arriba.
                        .requestMatchers(HttpMethod.GET, "/api/salud").permitAll()
                        // La página principal: planes a la venta, contacto y política de reembolso.
                        .requestMatchers(HttpMethod.GET, "/api/producto").permitAll()
                        // Animaciones de los ejercicios: contenido público y sin datos de usuarios.
                        .requestMatchers(HttpMethod.GET, "/animaciones/**").permitAll()
                        // Imágenes fijas de la web y la app (fondos, portadas, logo por defecto).
                        .requestMatchers(HttpMethod.GET, "/imagenes/**").permitAll()
                        // Aquí no se entra con una cuenta sino con una clave: la de una puerta o la de otro sistema.
                        .requestMatchers("/api/puerta/**").hasRole("PUERTA")
                        .requestMatchers("/api/v1/**").hasRole("SISTEMA")
                        // Toda la ruta, para que un endpoint nuevo quede cerrado sin tener que acordarse.
                        .requestMatchers("/api/plataforma/**").hasRole("SUPERADMIN")
                        // Y a la inversa: quien administra la plataforma no entra a nada de un gimnasio.
                        .anyRequest().access(AuthorizationManagers.allOf(
                                AuthenticatedAuthorizationManager.authenticated(),
                                AuthorizationManagers.not(AuthorityAuthorizationManager.hasRole("SUPERADMIN"))))
                )
                .sessionManagement(session -> session
                        .sessionCreationPolicy(SessionCreationPolicy.STATELESS)
                )
                .authenticationProvider(authenticationProvider())
                // Devuelve errores JSON coherentes para sesiones vencidas y accesos prohibidos.
                .exceptionHandling(errores -> errores
                        .authenticationEntryPoint((request, response, ex) -> respuestaError.escribir(
                                response, HttpStatus.UNAUTHORIZED, "NO_AUTENTICADO",
                                "Tu sesión expiró o no iniciaste sesión. Vuelve a iniciar sesión.", request))
                        .accessDeniedHandler((request, response, ex) -> respuestaError.escribir(
                                response, HttpStatus.FORBIDDEN, "ACCESO_DENEGADO",
                                "No tienes permisos para realizar esta acción.", request)))
                .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class);
        http.addFilterBefore(tenantContextFilter, JwtAuthenticationFilter.class);
        http.addFilterBefore(claveAccesoFilter, TenantContextFilter.class);

        return http.build();
    }

    @Bean
    public FilterRegistrationBean<TenantContextFilter> tenantContextFilterRegistration(
            TenantContextFilter filter) {
        FilterRegistrationBean<TenantContextFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    public FilterRegistrationBean<ClaveAccesoFilter> claveAccesoFilterRegistration(ClaveAccesoFilter filter) {
        FilterRegistrationBean<ClaveAccesoFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(java.util.Arrays.asList(allowedOrigins.split("\\s*,\\s*")));
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of(
                "Authorization", "Content-Type", "Idempotency-Key", "X-Sucursal-Id", "X-Gimnasio-Slug", "X-Requested-With", "Accept"
        ));
        configuration.setExposedHeaders(List.of("Idempotency-Replayed"));
        configuration.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", configuration);
        return source;
    }

    @Bean
    public AuthenticationProvider authenticationProvider() {

        DaoAuthenticationProvider authProvider =
                new DaoAuthenticationProvider(userDetailsService);

        authProvider.setPasswordEncoder(passwordEncoder());

        return authProvider;
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration config) {
        return config.getAuthenticationManager();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
