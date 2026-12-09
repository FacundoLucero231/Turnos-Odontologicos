package com.globalodontologia.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

/**
 * Verificación de la tarea 6.2 (fix CSRF de D6): el backend entrega el token al navegador en el
 * cookie {@code XSRF-TOKEN} con {@code HttpOnly=false} y acepta su valor crudo en la cabecera
 * {@code X-XSRF-TOKEN}, que es exactamente lo que el cliente ya envía (tarea 2.3, {@code
 * cliente-api.ts}).
 *
 * <p>El bootstrap del cliente es {@code GET /api/auth/me}: aunque responda 401, la respuesta debe
 * portar el cookie para que el JS pueda leerlo y firmar la escritura posterior.
 *
 * <p>El rate limit se sube a 1000 porque los intentos acumulados de admin@consultorio.local en la
 * ventana de 60 s dispararían un 429 espurio (mismo motivo que {@code AuthLoginIntegrationTest}).
 *
 * <p><b>Aislamiento de contexto</b>: este test exige el {@code CsrfFilter} real con el repositorio
 * de cookies. Los tests que usan {@code .with(csrf())} (spring-security-test) reemplazan
 * <b>permanentemente</b> el repositorio de ese filtro compartido por uno de sesión, vía reflexión
 * ({@code WebTestUtils.setCsrfTokenRepository}), dentro del contexto de aplicación compartido. Por
 * eso la anotación {@code @TestPropertySource} agrega además una propiedad única: Spring Test le
 * asigna a esta clase un contexto propio y la contaminación no alcanza a estas aserciones de cookie
 * (verificado: sin la propiedad, los tests fallan si corren después de cualquier {@code
 * .with(csrf())} del paquete {@code api}).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@TestPropertySource(
    properties = {"app.auth.rate-limit.max-attempts=1000", "app.csrf.cookie-test-isolation=true"})
class CsrfTokenCookieIntegrationTest {

  private static final String PASSWORD_ADMIN = UsuarioTestSupport.PASSWORD;
  private static final String COOKIE_CSRF = "XSRF-TOKEN";
  private static final String CABECERA_CSRF = "X-XSRF-TOKEN";

  @Autowired private MockMvc mockMvc;
  @Autowired private JdbcTemplate jdbcTemplate;

  /** Escenario «Bootstrap CSRF»: el GET de arranque emite el cookie XSRF-TOKEN legible por JS. */
  @Test
  void getAuthMeSinSesionEmiteCookieXsrfTokenLegiblePorJavascript() throws Exception {
    mockMvc
        .perform(get("/api/auth/me"))
        .andExpect(status().isUnauthorized())
        .andExpect(cookie().exists(COOKIE_CSRF))
        .andExpect(cookie().httpOnly(COOKIE_CSRF, false));
  }

  /**
   * Escenario «Login con token del cookie»: el valor crudo del cookie viaja en la cabecera
   * X-XSRF-TOKEN y el login no es rechazado por CSRF (contrato D6 del cliente).
   */
  @Test
  void postLoginConCabeceraCsrfTomadaDelCookieResponde200() throws Exception {
    String emailAdmin = UsuarioTestSupport.crearAdmin(jdbcTemplate, true);
    String token = bootstrapCsrf();

    mockMvc
        .perform(
            post("/api/auth/login")
                .cookie(new Cookie(COOKIE_CSRF, token))
                .header(CABECERA_CSRF, token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(credenciales(emailAdmin, PASSWORD_ADMIN)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.rol").value("ADMIN"));
  }

  /** Triangulación: con cookie presente pero SIN cabecera, el POST sigue respondiendo 403. */
  @Test
  void postLoginConCookiePeroSinCabeceraCsrfResponde403() throws Exception {
    mockMvc
        .perform(
            post("/api/auth/login")
                .cookie(new Cookie(COOKIE_CSRF, "token-fabricado-sin-correspondencia"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(credenciales("csrf@globalodontologia.test", PASSWORD_ADMIN)))
        .andExpect(status().isForbidden());
  }

  /** Triangulación: una cabecera con valor distinto del cookie también responde 403. */
  @Test
  void postLoginConCabeceraCsrfDistintaDelCookieResponde403() throws Exception {
    String token = "token-fabricado-sin-correspondencia";

    mockMvc
        .perform(
            post("/api/auth/login")
                .cookie(new Cookie(COOKIE_CSRF, token))
                .header(CABECERA_CSRF, token + "-alterado")
                .contentType(MediaType.APPLICATION_JSON)
                .content(credenciales("csrf@globalodontologia.test", PASSWORD_ADMIN)))
        .andExpect(status().isForbidden());
  }

  /**
   * Triangulación: el health check público también emite el cookie (mismo contrato en todo GET).
   */
  @Test
  void getHealthPublicoTambienEmiteCookieXsrfToken() throws Exception {
    mockMvc
        .perform(get("/api/health"))
        .andExpect(status().isOk())
        .andExpect(cookie().exists(COOKIE_CSRF))
        .andExpect(cookie().httpOnly(COOKIE_CSRF, false));
  }

  /**
   * Reproduce el bootstrap del cliente (D6): {@code GET /api/auth/me} y devuelve el valor del
   * cookie {@code XSRF-TOKEN}; falla con mensaje claro si el servidor no lo emitió.
   */
  private String bootstrapCsrf() throws Exception {
    MvcResult resultado =
        mockMvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized()).andReturn();
    Cookie cookie = resultado.getResponse().getCookie(COOKIE_CSRF);
    assertThat(cookie)
        .as("el servidor no emitió el cookie %s en GET /api/auth/me", COOKIE_CSRF)
        .isNotNull();
    assertThat(cookie.getValue()).as("el cookie %s llegó vacío", COOKIE_CSRF).isNotBlank();
    return cookie.getValue();
  }

  private String credenciales(String email, String password) {
    return "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}";
  }
}
