package com.globalodontologia.infrastructure.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.function.Supplier;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.context.DelegatingSecurityContextRepository;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.RequestAttributeSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.web.csrf.CsrfTokenRequestHandler;

/**
 * Configuración de seguridad del MVP (design.md D1, D2 y D7).
 *
 * <ul>
 *   <li><b>D1</b>: autenticación por sesión del servidor con cookie {@code httpOnly} (no JWT); la
 *       sesión se crea al hacer login y caduca por inactividad.
 *   <li><b>D2</b>: CSRF habilitado con token sincronizador por cabecera {@code X-XSRF-TOKEN}; el
 *       token vive en el cookie {@code XSRF-TOKEN} ({@code HttpOnly=false}, fix D6 de C-07) y el
 *       frontend lo obtiene en {@code GET /api/auth/me}.
 *   <li><b>D7</b>: los errores de autenticación responden ProblemDetail (RFC 9457).
 *   <li><b>RN-30</b>: denegación por defecto — solo la allowlist pública es {@code permitAll}.
 * </ul>
 */
@Configuration
@EnableWebSecurity
@EnableConfigurationProperties(AuthProperties.class)
public class SecurityConfig {

  /** Allowlist pública: reserva de turnos (login) y health check del monitoreo. */
  private static final String LOGIN_PATH = "/api/auth/login";

  private static final String HEALTH_PATH = "/api/health";

  /** Despacho interno de errores de Spring Boot; se deja público para no enmascarar 404/500. */
  private static final String ERROR_PATH = "/error";

  @Bean
  public SecurityFilterChain securityFilterChain(
      HttpSecurity http,
      ProblemDetailAuthenticationEntryPoint authenticationEntryPoint,
      SecurityContextRepository securityContextRepository)
      throws Exception {
    http.authorizeHttpRequests(
            authorization ->
                authorization
                    .requestMatchers(HttpMethod.POST, LOGIN_PATH)
                    .permitAll()
                    .requestMatchers(HttpMethod.GET, HEALTH_PATH)
                    .permitAll()
                    .requestMatchers(ERROR_PATH)
                    .permitAll()
                    // Denegación por defecto (RN-30): todo lo demás exige sesión válida.
                    .anyRequest()
                    .authenticated())
        // El mismo repositorio para cargar (filtro) y guardar (login): D1.
        .securityContext(context -> context.securityContextRepository(securityContextRepository))
        // CSRF activo con token en cookie XSRF-TOKEN (D2 / D6 de C-07).
        .csrf(
            csrf ->
                csrf.csrfTokenRepository(csrfTokenRepository())
                    .csrfTokenRequestHandler(
                        new EagerCsrfTokenRequestHandler(new CsrfTokenRequestAttributeHandler())))
        .exceptionHandling(
            exception -> exception.authenticationEntryPoint(authenticationEntryPoint));
    return http.build();
  }

  /**
   * Repositorio de tokens CSRF en cookie {@code XSRF-TOKEN} legible por JS (D2 + D6 de C-07): el
   * cliente lee el cookie y envía su valor crudo en {@code X-XSRF-TOKEN}.
   */
  @Bean
  public CsrfTokenRepository csrfTokenRepository() {
    return CookieCsrfTokenRepository.withHttpOnlyFalse();
  }

  /**
   * Repositorio del contexto de seguridad (D1): primero request (para el dispatch de errores) y
   * luego sesión HTTP, que es donde la cookie {@code httpOnly} porta la identidad.
   */
  @Bean
  public SecurityContextRepository securityContextRepository() {
    return new DelegatingSecurityContextRepository(
        new RequestAttributeSecurityContextRepository(),
        new HttpSessionSecurityContextRepository());
  }

  /** Hash de contraseñas BCrypt (SU-08 / spec auth-rbac): algoritmo único para todo el sistema. */
  @Bean
  public PasswordEncoder passwordEncoder() {
    return new BCryptPasswordEncoder();
  }

  /**
   * Handler CSRF que resuelve el token en <b>toda</b> petición antes de continuar (gap D6 de C-07).
   *
   * <p>Spring Security 6 carga el token de forma diferida: {@code CsrfFilter} solo lo resuelve en
   * las peticiones que exigen validación (POST y demás), de modo que con {@code
   * CookieCsrfTokenRepository} el cookie {@code XSRF-TOKEN} nunca se emitiría en los GET de
   * arranque del cliente ({@code GET /api/auth/me}). Al tocar el token acá, el repositorio lo
   * genera y guarda —emitiendo el cookie— también en GET.
   *
   * <p>Se delega en {@link CsrfTokenRequestAttributeHandler} (sin máscara XOR): el cliente envía el
   * valor <b>crudo</b> del cookie en {@code X-XSRF-TOKEN} (convención Angular que documenta {@code
   * CookieCsrfTokenRepository}, tarea 2.3), y el handler XOR exigiría el token enmascarado y
   * rechazaría esa cabecera con 403.
   */
  private static final class EagerCsrfTokenRequestHandler implements CsrfTokenRequestHandler {

    private final CsrfTokenRequestHandler delegado;

    EagerCsrfTokenRequestHandler(CsrfTokenRequestHandler delegado) {
      this.delegado = delegado;
    }

    @Override
    public void handle(
        HttpServletRequest request, HttpServletResponse response, Supplier<CsrfToken> csrfToken) {
      // Fuerza la resolución: si no hay token, el repositorio lo genera y guarda (emite cookie).
      csrfToken.get();
      this.delegado.handle(request, response, csrfToken);
    }

    @Override
    public String resolveCsrfTokenValue(HttpServletRequest request, CsrfToken csrfToken) {
      return this.delegado.resolveCsrfTokenValue(request, csrfToken);
    }
  }
}
