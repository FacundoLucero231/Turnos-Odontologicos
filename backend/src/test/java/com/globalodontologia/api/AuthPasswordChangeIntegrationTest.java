package com.globalodontologia.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * Verificación de la tarea 3.1 (spec auth-rbac «Cambio obligatorio de contraseña en el primer
 * login», design D6): mientras {@code debe_cambiar_password = true} cualquier endpoint protegido
 * responde 428 {@code CAMBIO_PASSWORD_PENDIENTE}; el cambio exitoso re-hashea con BCrypt, limpia el
 * flag, audita y habilita el acceso; una contraseña vacía o corta responde 400 sin cambios.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@TestPropertySource(properties = "app.auth.rate-limit.max-attempts=1000")
class AuthPasswordChangeIntegrationTest {

  private static final String PASSWORD_ADMIN = UsuarioTestSupport.PASSWORD;
  private static final String PASSWORD_NUEVA = "NuevaClave123!";

  @Autowired private MockMvc mockMvc;
  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private PasswordEncoder passwordEncoder;

  /** Admin propio del test con el flag de cambio activo (primer login), creado en cada login(). */
  private String emailAdmin;

  /** Scenario «Primer login del ADMIN provisorio»: la barrera 428 cubre todo lo protegido. */
  @Test
  void conFlagActivoCualquierEndpointProtegidoResponde428() throws Exception {
    MockHttpSession session = login();

    mockMvc
        .perform(get("/api/auth/me").session(session))
        .andExpect(status().isPreconditionRequired())
        .andExpect(jsonPath("$.codigo").value("CAMBIO_PASSWORD_PENDIENTE"));

    // Incluso el cierre de sesión queda tras la barrera: solo login y el cambio están exentos (D6).
    mockMvc
        .perform(post("/api/auth/logout").with(csrf()).session(session))
        .andExpect(status().isPreconditionRequired());
  }

  /** Scenario «Cambio exitoso de contraseña»: flag en false, hash nuevo y acceso habilitado. */
  @Test
  void cambioExitosoHabilitaElAccesoYFlagEnFalse() throws Exception {
    MockHttpSession session = login();
    mockMvc
        .perform(get("/api/auth/me").session(session))
        .andExpect(status().isPreconditionRequired());

    mockMvc
        .perform(
            post("/api/auth/change-password")
                .with(csrf().asHeader())
                .session(session)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"password\":\"" + PASSWORD_NUEVA + "\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.rol").value("ADMIN"))
        .andExpect(jsonPath("$.debe_cambiar_password").value(false));

    // El acceso normal queda habilitado con la misma sesión.
    mockMvc.perform(get("/api/auth/me").session(session)).andExpect(status().isOk());

    // El hash quedó re-hasheado con BCrypt y el flag limpiado en BD.
    String hash =
        jdbcTemplate.queryForObject(
            "SELECT password_hash FROM usuario WHERE email = ?", String.class, emailAdmin);
    assertThat(passwordEncoder.matches(PASSWORD_NUEVA, hash)).isTrue();
    assertThat(passwordEncoder.matches(PASSWORD_ADMIN, hash)).isFalse();
    Boolean flag =
        jdbcTemplate.queryForObject(
            "SELECT debe_cambiar_password FROM usuario WHERE email = ?", Boolean.class, emailAdmin);
    assertThat(flag).isFalse();

    // El cambio quedó auditado (sin contraseña en el detalle).
    Integer filas =
        jdbcTemplate.queryForObject(
            "SELECT COUNT(*)::int FROM auditoria_log WHERE accion = 'CAMBIO_PASSWORD' "
                + "AND detalle->>'email' = ?",
            Integer.class,
            emailAdmin);
    assertThat(filas).isPositive();
    String detalle =
        jdbcTemplate.queryForObject(
            "SELECT detalle::text FROM auditoria_log WHERE accion = 'CAMBIO_PASSWORD' "
                + "AND detalle->>'email' = ? ORDER BY id DESC LIMIT 1",
            String.class,
            emailAdmin);
    assertThat(detalle).doesNotContain(PASSWORD_NUEVA).doesNotContain(PASSWORD_ADMIN);
  }

  /** Scenario «Contraseña nueva vacía»: 400 y el flag permanece sin cambios. */
  @Test
  void contrasenaVaciaResponde400SinCambios() throws Exception {
    MockHttpSession session = login();

    mockMvc
        .perform(
            post("/api/auth/change-password")
                .with(csrf().asHeader())
                .session(session)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"password\":\"\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.codigo").value("CONTRASENA_INVALIDA"));

    assertFlagIntactoYHashOriginal();
    mockMvc
        .perform(get("/api/auth/me").session(session))
        .andExpect(status().isPreconditionRequired());
  }

  /** Triangulación de la validación: una contraseña por debajo del mínimo también es 400. */
  @Test
  void contrasenaCortaResponde400SinCambios() throws Exception {
    MockHttpSession session = login();

    mockMvc
        .perform(
            post("/api/auth/change-password")
                .with(csrf().asHeader())
                .session(session)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"password\":\"corta1\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.codigo").value("CONTRASENA_INVALIDA"));

    assertFlagIntactoYHashOriginal();
  }

  /** El flag sigue activo y el hash sigue siendo el original (contraseña provisional). */
  private void assertFlagIntactoYHashOriginal() {
    Boolean flag =
        jdbcTemplate.queryForObject(
            "SELECT debe_cambiar_password FROM usuario WHERE email = ?", Boolean.class, emailAdmin);
    assertThat(flag).isTrue();
    String hash =
        jdbcTemplate.queryForObject(
            "SELECT password_hash FROM usuario WHERE email = ?", String.class, emailAdmin);
    assertThat(passwordEncoder.matches(PASSWORD_ADMIN, hash)).isTrue();
  }

  /** Inicia sesión con un admin propio (flag de cambio activo) y devuelve la sesión. */
  private MockHttpSession login() throws Exception {
    emailAdmin = UsuarioTestSupport.crearAdmin(jdbcTemplate, true);
    var resultado =
        mockMvc
            .perform(
                post("/api/auth/login")
                    .with(csrf().asHeader())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        "{\"email\":\""
                            + emailAdmin
                            + "\",\"password\":\""
                            + PASSWORD_ADMIN
                            + "\"}"))
            .andExpect(status().isOk())
            .andReturn();
    MockHttpSession session = (MockHttpSession) resultado.getRequest().getSession(false);
    assertThat(session).isNotNull();
    return session;
  }
}
