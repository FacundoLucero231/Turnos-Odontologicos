package com.globalodontologia.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

/**
 * Verificación de la tarea 2.5 (spec auth-rbac «Usuario actual», «Cierre de sesión» y «Sesión
 * expirable con 401 en token inválido»): {@code GET /api/auth/me} devuelve id, email, rol y flag
 * del autenticado y 401 sin sesión; {@code POST /api/auth/logout} invalida la sesión en el servidor
 * y toda petición posterior con esa sesión responde 401 (flujo 1).
 *
 * <p>Desde la tarea 3.1 la barrera 428 (D6) cubre todo lo protegido mientras {@code
 * debe_cambiar_password = true}, así que estos tests bajan el flag del admin sembrado (rollback
 * automático por la anotación {@code @Transactional}) para ejercitar el flujo normal.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@TestPropertySource(properties = "app.auth.rate-limit.max-attempts=1000")
class AuthSessionIntegrationTest {

  private static final String PASSWORD_ADMIN = UsuarioTestSupport.PASSWORD;
  private static final String SPRING_SECURITY_CONTEXT = "SPRING_SECURITY_CONTEXT";

  @Autowired private MockMvc mockMvc;
  @Autowired private ObjectMapper objectMapper;
  @Autowired private JdbcTemplate jdbcTemplate;

  /** Admin propio del test (flag de cambio en false), creado al inicio de cada escenario. */
  private String emailAdmin;

  /** Scenario «Sesión válida»: 200 con id, email, rol y flag de cambio de contraseña. */
  @Test
  void meConSesionValidaResponde200ConIdEmailRolYFlag() throws Exception {
    emailAdmin = UsuarioTestSupport.crearAdmin(jdbcTemplate, false);
    MockHttpSession session = login();

    MvcResult resultado =
        mockMvc
            .perform(get("/api/auth/me").session(session))
            .andExpect(status().isOk())
            .andReturn();

    JsonNode cuerpo = objectMapper.readTree(resultado.getResponse().getContentAsString());
    assertThat(cuerpo.get("id").asLong()).isPositive();
    assertThat(cuerpo.get("email").asText()).isEqualTo(emailAdmin);
    assertThat(cuerpo.get("rol").asText()).isEqualTo("ADMIN");
    // Flag presente y en false: el login() de este test limpia el flag del seed (ver clase).
    assertThat(cuerpo.get("debe_cambiar_password").asBoolean()).isFalse();
    // El identity no filtra el hash de la contraseña (RN-33 / D1).
    assertThat(cuerpo.has("passwordHash")).isFalse();
    assertThat(cuerpo.has("password_hash")).isFalse();
  }

  /** Scenario «Sin sesión»: 401 sin ejecutar la lógica del endpoint. */
  @Test
  void meSinSesionResponde401() throws Exception {
    mockMvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
  }

  /** Scenario «Uso posterior al logout»: la misma sesión invalidada responde 401. */
  @Test
  void trasLogoutLaMismaSesionResponde401() throws Exception {
    emailAdmin = UsuarioTestSupport.crearAdmin(jdbcTemplate, false);
    MockHttpSession session = login();

    mockMvc
        .perform(post("/api/auth/logout").with(csrf()).session(session))
        .andExpect(status().isOk());

    assertThat(session.isInvalid()).isTrue();
    mockMvc.perform(get("/api/auth/me").session(session)).andExpect(status().isUnauthorized());
  }

  /** Scenario «Token expirado»: sin contexto en la sesión, 401 (equivale a sesión vencida). */
  @Test
  void sesionExpiradaResponde401() throws Exception {
    emailAdmin = UsuarioTestSupport.crearAdmin(jdbcTemplate, false);
    MockHttpSession session = login();
    // La expiración destruye el contexto de seguridad de la sesión HTTP: se simula removiendo el
    // atributo que el contenedor mantendría hasta vencer el timeout.
    session.removeAttribute(SPRING_SECURITY_CONTEXT);

    mockMvc.perform(get("/api/auth/me").session(session)).andExpect(status().isUnauthorized());
  }

  /** Inicia sesión con el admin propio del test y devuelve la sesión HTTP resultante. */
  private MockHttpSession login() throws Exception {
    // Barrera 428 (tarea 3.1): el admin propio nace con el flag en false, de modo que /me y
    // /logout ejercitan el flujo normal de la tarea 2.5.
    MvcResult resultado =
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
