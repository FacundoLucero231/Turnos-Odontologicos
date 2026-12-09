package com.globalodontologia.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.servlet.http.HttpSession;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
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
 * Verificación de la tarea 2.1 (spec auth-rbac «Login del personal»): {@code POST /api/auth/login}
 * con BCrypt, chequeo de {@code activo = true} y respuesta genérica ante credenciales inválidas
 * (RN-33). La sesión se materializa en el atributo de sesión {@code SPRING_SECURITY_CONTEXT} (D1:
 * sesión del servidor, no JWT).
 *
 * <p>El rate limit (tarea 2.2) se sube a 1000 porque este test comparte contexto con el resto de
 * tests de login: sin esto, los intentos acumulados de admin@consultorio.local en la ventana de 60
 * s dispararían un 429 espurio. La ventana 5/60 real se valida en {@code
 * AuthRateLimitIntegrationTest}.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@TestPropertySource(properties = "app.auth.rate-limit.max-attempts=1000")
class AuthLoginIntegrationTest {

  private static final String PASSWORD_ADMIN = UsuarioTestSupport.PASSWORD;
  private static final String ATRIBUTO_SESION_SEGURIDAD = "SPRING_SECURITY_CONTEXT";

  @Autowired private MockMvc mockMvc;
  @Autowired private JdbcTemplate jdbcTemplate;

  /** Escenario «Credenciales correctas de usuario activo»: 200 con rol, flag y sesión creada. */
  @Test
  void loginCorrectoResponde200ConRolFlagYSesion() throws Exception {
    String emailAdmin = UsuarioTestSupport.crearAdmin(jdbcTemplate, true);
    MvcResult resultado =
        mockMvc
            .perform(
                post("/api/auth/login")
                    .with(csrf().asHeader())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(credenciales(emailAdmin, PASSWORD_ADMIN)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.rol").value("ADMIN"))
            .andExpect(jsonPath("$.debe_cambiar_password").value(true))
            .andExpect(jsonPath("$.passwordHash").doesNotExist())
            .andExpect(jsonPath("$.email").doesNotExist())
            .andReturn();

    assertThat(atributoSesionSeguridad(resultado)).isNotNull();
  }

  /** Escenario «Contraseña inválida»: 401 ProblemDetail genérico (RN-33) y sin sesión de acceso. */
  @Test
  void loginConContrasenaIncorrectaResponde401SinSesion() throws Exception {
    String emailAdmin = UsuarioTestSupport.crearAdmin(jdbcTemplate, false);
    MvcResult resultado =
        mockMvc
            .perform(
                post("/api/auth/login")
                    .with(csrf().asHeader())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(credenciales(emailAdmin, "contraseña-mala")))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.codigo").value("CREDENCIALES_INVALIDAS"))
            .andReturn();

    assertThat(atributoSesionSeguridad(resultado)).isNull();
  }

  /** Escenario «Usuario inactivo»: 401 con la misma respuesta genérica, sin filtrar el motivo. */
  @Test
  void loginConUsuarioInactivoResponde401() throws Exception {
    String emailInactivo = crearUsuarioInactivo();

    mockMvc
        .perform(
            post("/api/auth/login")
                .with(csrf().asHeader())
                .contentType(MediaType.APPLICATION_JSON)
                .content(credenciales(emailInactivo, PASSWORD_ADMIN)))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.codigo").value("CREDENCIALES_INVALIDAS"));
  }

  /** Triangulación de la respuesta genérica (RN-33): email inexistente → mismo 401. */
  @Test
  void loginConEmailInexistenteResponde401() throws Exception {
    String emailDesconocido = "nadie-" + UUID.randomUUID() + "@consultorio.local";

    mockMvc
        .perform(
            post("/api/auth/login")
                .with(csrf().asHeader())
                .contentType(MediaType.APPLICATION_JSON)
                .content(credenciales(emailDesconocido, PASSWORD_ADMIN)))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.codigo").value("CREDENCIALES_INVALIDAS"));
  }

  /**
   * Triangulación del éxito: el login registra el acceso en {@code ultimo_acceso} (KB §Usuario).
   */
  @Test
  void loginExitosoActualizaUltimoAcceso() throws Exception {
    String emailAdmin = UsuarioTestSupport.crearAdmin(jdbcTemplate, false);
    Timestamp accesoViejo = Timestamp.from(Instant.parse("2020-01-01T00:00:00Z"));
    jdbcTemplate.update(
        "UPDATE usuario SET ultimo_acceso = ? WHERE email = ?", accesoViejo, emailAdmin);

    mockMvc
        .perform(
            post("/api/auth/login")
                .with(csrf().asHeader())
                .contentType(MediaType.APPLICATION_JSON)
                .content(credenciales(emailAdmin, PASSWORD_ADMIN)))
        .andExpect(status().isOk());

    Timestamp ultimoAcceso =
        jdbcTemplate.queryForObject(
            "SELECT ultimo_acceso FROM usuario WHERE email = ?", Timestamp.class, emailAdmin);
    assertThat(ultimoAcceso).isAfter(accesoViejo);
  }

  /**
   * Devuelve el atributo de sesión que prueba la sesión del servidor (D1), o {@code null} si la
   * petición no creó sesión. Se lee del request porque el filtro de seguridad solo carga (no
   * guarda): quien guarda es el login, explícitamente.
   */
  private static Object atributoSesionSeguridad(MvcResult resultado) {
    HttpSession sesion = resultado.getRequest().getSession(false);
    return sesion == null ? null : sesion.getAttribute(ATRIBUTO_SESION_SEGURIDAD);
  }

  /** Usuario propio inactivo con la contraseña conocida (la correcta, para aislar el motivo). */
  private String crearUsuarioInactivo() {
    return UsuarioTestSupport.crearUsuario(jdbcTemplate, "ADMIN", false, false);
  }

  private String credenciales(String email, String password) {
    return "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}";
  }
}
