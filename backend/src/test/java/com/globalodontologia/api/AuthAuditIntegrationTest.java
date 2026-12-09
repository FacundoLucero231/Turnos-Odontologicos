package com.globalodontologia.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * Verificación de la tarea 2.4 (spec auth-rbac «Auditoría de accesos de login», design D5): cada
 * login escribe una fila en {@code auditoria_log} por INSERT directo — {@code LOGIN} con el {@code
 * usuario_id} correspondiente y {@code LOGIN_FALLIDO} con {@code usuario_id} NULL cuando el email
 * no existe— nunca con la contraseña, y con {@code actor_tipo = 'USUARIO'} y {@code recurso =
 * 'AUTH'}.
 *
 * <p>La ventana de rate limit se sube a 1000 para que los logins fallidos del mismo contexto no
 * disparen 429 (la ventana real 5/60 vive en {@code AuthRateLimitIntegrationTest}).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@TestPropertySource(properties = "app.auth.rate-limit.max-attempts=1000")
class AuthAuditIntegrationTest {

  private static final String PASSWORD_ADMIN = UsuarioTestSupport.PASSWORD;
  private static final String PASSWORD_INTENTO = "secreto-que-no-debe-auditar-99";

  @Autowired private MockMvc mockMvc;
  @Autowired private JdbcTemplate jdbcTemplate;

  /** Scenario «Login exitoso»: fila {@code LOGIN} con el {@code usuario_id} del autenticado. */
  @Test
  void loginExitosoRegistraFilaLoginConUsuario() throws Exception {
    String email = crearUsuarioUnico();
    Long usuarioId =
        jdbcTemplate.queryForObject("SELECT id FROM usuario WHERE email = ?", Long.class, email);

    mockMvc
        .perform(
            post("/api/auth/login")
                .with(csrf().asHeader())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD_ADMIN + "\"}"))
        .andExpect(status().isOk());

    Map<String, Object> fila = ultimaFilaAuditoria("LOGIN", email);
    assertThat(fila).isNotNull();
    assertThat(fila.get("usuario_id")).isEqualTo(usuarioId);
    assertThat(fila.get("actor_tipo")).isEqualTo("USUARIO");
    assertThat(fila.get("recurso")).isEqualTo("AUTH");
    assertThat(detalleDe(fila)).doesNotContain(PASSWORD_ADMIN);
  }

  /**
   * Scenario «Login fallido con email inexistente»: fila {@code LOGIN_FALLIDO} con usuario NULL.
   */
  @Test
  void loginFallidoConEmailInexistenteRegistraFilaSinUsuario() throws Exception {
    String email = "nadie-" + UUID.randomUUID() + "@consultorio.local";

    mockMvc
        .perform(
            post("/api/auth/login")
                .with(csrf().asHeader())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD_INTENTO + "\"}"))
        .andExpect(status().isUnauthorized());

    Map<String, Object> fila = ultimaFilaAuditoria("LOGIN_FALLIDO", email);
    assertThat(fila).isNotNull();
    assertThat(fila.get("usuario_id")).isNull();
    assertThat(fila.get("actor_tipo")).isEqualTo("USUARIO");
    assertThat(fila.get("recurso")).isEqualTo("AUTH");
    assertThat(detalleDe(fila)).doesNotContain(PASSWORD_INTENTO);
  }

  /**
   * Triangulación: contraseña incorrecta sobre un email existente también es {@code LOGIN_FALLIDO}.
   */
  @Test
  void loginFallidoPorContrasenaRegistraFilaConUsuario() throws Exception {
    String email = crearUsuarioUnico();
    Long usuarioId =
        jdbcTemplate.queryForObject("SELECT id FROM usuario WHERE email = ?", Long.class, email);

    mockMvc
        .perform(
            post("/api/auth/login")
                .with(csrf().asHeader())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD_INTENTO + "\"}"))
        .andExpect(status().isUnauthorized());

    Map<String, Object> fila = ultimaFilaAuditoria("LOGIN_FALLIDO", email);
    assertThat(fila).isNotNull();
    assertThat(fila.get("usuario_id")).isEqualTo(usuarioId);
    assertThat(detalleDe(fila)).doesNotContain(PASSWORD_INTENTO);
  }

  /** Trae la fila más reciente del evento para el email dado (emails únicos ⇒ sin ambigüedad). */
  private Map<String, Object> ultimaFilaAuditoria(String accion, String email) {
    return jdbcTemplate.queryForMap(
        "SELECT usuario_id, actor_tipo, accion, recurso, detalle FROM auditoria_log "
            + "WHERE accion = ? AND detalle->>'email' = ? ORDER BY id DESC LIMIT 1",
        accion,
        email);
  }

  private String detalleDe(Map<String, Object> fila) {
    return String.valueOf(fila.get("detalle"));
  }

  /** Usuario único propio, con la contraseña conocida {@code PASSWORD_ADMIN}. */
  private String crearUsuarioUnico() {
    return UsuarioTestSupport.crearAdmin(jdbcTemplate, false);
  }
}
