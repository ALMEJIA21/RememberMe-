package com.rememberme.app.config;

import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Configuración central de seguridad de la aplicación.
 * <p>
 * Define dos capas de autorización que trabajan juntas:
 * <ol>
 *   <li><b>A nivel de URL</b> (este filtro): cada prefijo de ruta ({@code /cuidador/**},
 *       {@code /paciente/**}, {@code /admin/**}) solo es accesible para el rol correspondiente.
 *       Esto bloquea el acceso cruzado entre roles (p. ej. un paciente no puede ni cargar
 *       las páginas del cuidador).</li>
 *   <li><b>A nivel de método</b> (habilitada con {@link EnableMethodSecurity}, usada con
 *       {@code @PreAuthorize} en los servicios): protege operaciones puntuales independientemente
 *       de la ruta.</li>
 * </ol>
 * Ninguna de las dos capas evita que un cuidador autorizado opere sobre el paciente de <i>otro</i>
 * cuidador (eso es un problema de "mismo rol, distinto dueño del dato", no de rol); esa validación
 * multi-tenant vive en la capa de servicio (ver {@code validarAccesoMultiTenant} en los servicios
 * de tomas, pacientes y medicamentos).
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final CustomAuthSuccessHandler customAuthSuccessHandler;

    /**
     * BCrypt con factor de costo 12 para el hashing de contraseñas de todos los usuarios.
     */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            .authorizeHttpRequests(auth -> auth
                // Recursos públicos y estáticos
                .requestMatchers(
                    "/", "/index", "/auth/**", "/error",
                    "/css/**", "/js/**", "/images/**", "/fonts/**",
                    "/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**"
                ).permitAll()

                // Control estricto por rol: cada área del aplicativo es exclusiva de un rol
                .requestMatchers("/cuidador/**").hasAuthority("ROL_CUIDADOR")
                .requestMatchers("/paciente/**").hasAuthority("ROL_PACIENTE")
                .requestMatchers("/admin/**").hasAuthority("ROL_ADMIN")

                // Guías: lectura autenticada, publicación exclusiva del administrador
                .requestMatchers(HttpMethod.POST, "/guias/publicar").hasAuthority("ROL_ADMIN")
                .requestMatchers("/guias/**").authenticated()

                .anyRequest().authenticated()
            )
            .formLogin(form -> form
                .loginPage("/auth/login")
                .loginProcessingUrl("/auth/login")
                .usernameParameter("correo")
                .passwordParameter("contrasena")
                .successHandler(customAuthSuccessHandler)
                .failureUrl("/auth/login?error=true")
                .permitAll()
            )
            .logout(logout -> logout
                .logoutUrl("/auth/logout")
                .logoutSuccessUrl("/auth/login?logout=true")
                .invalidateHttpSession(true)
                .deleteCookies("JSESSIONID")
                .permitAll()
            );

        return http.build();
    }
}