package com.globalodontologia.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.globalodontologia.domain.Usuario;
import com.globalodontologia.infrastructure.security.UsuariosInicialesBootstrap.Resultado;
import java.util.UUID;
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
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

/**
 * Contraseñas iniciales por variable de entorno (decisión 2026-12-09, regla 18): el seed deja a
 * admin y asistente con un marcador inutilizable y el bootstrap aplica el hash BCrypt de {@code
 * ADMIN_INITIAL_PASSWORD} / {@code ASISTENTE_INITIAL_PASSWORD} solo si el usuario existe, sigue con
 * {@code debe_cambiar_password = TRUE} y su hash es el marcador. Los usuarios se crean dentro de la
 * transacción del test (rollback): ningún escenario depende de los datos de la base de desarrollo.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@TestPropertySource(properties = "app.auth.rate-limit.max-attempts=1000")
class UsuariosInicialesBootstrapIntegrationTest {

  /** Contraseña inicial ficticia, exclusiva de este test. */
  private static final String PASSWORD_INICIAL = "Fixture-Inicial-2026";

  @Autowired private UsuariosInicialesBootstrap bootstrap;
  @Autowired private MockMvc mockMvc;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private PasswordEncoder passwordEncoder;

  /** Variable definida: el admin pendiente queda con contraseña utilizable y cambio obligatorio. */
  @Test
  void conVariableDefinidaElAdminPuedeLoguearseYDebeCambiarla() throws Exception {
    String email = crearUsuarioPendiente("ADMIN");

    Resultado resultado = bootstrap.aplicarPasswordInicial(email, PASSWORD_INICIAL);

    assertThat(resultado).isEqualTo(Resultado.APLICADA);
    assertThat(debeCambiarPassword(email)).isTrue();
    MockHttpSession session = loginExitoso(email, PASSWORD_INICIAL);
    mockMvc
        .perform(get("/api/auth/me").session(session))
        .andExpect(status().isPreconditionRequired())
        .andExpect(jsonPath("$.codigo").value("CAMBIO_PASSWORD_PENDIENTE"));
  }

  /** Triangulación con el asistente: mismo mecanismo, otro rol. */
  @Test
  void conVariableDefinidaElAsistentePuedeLoguearse() throws Exception {
    String email = crearUsuarioPendiente("ASISTENTE");

    assertThat(bootstrap.aplicarPasswordInicial(email, PASSWORD_INICIAL))
        .isEqualTo(Resultado.APLICADA);

    assertThat(passwordEncoder.matches(PASSWORD_INICIAL, hashDe(email))).isTrue();
    loginExitoso(email, PASSWORD_INICIAL);
  }

  /** La aplicación queda auditada con actor SISTEMA y sin la contraseña en el detalle. */
  @Test
  void laAplicacionQuedaAuditadaComoSistemaSinLaContrasena() {
    String email = crearUsuarioPendiente("ADMIN");
    Long id = jdbc.queryForObject("SELECT id FROM usuario WHERE email = ?", Long.class, email);

    bootstrap.aplicarPasswordInicial(email, PASSWORD_INICIAL);

    var fila =
        jdbc.queryForMap(
            "SELECT actor_tipo, usuario_id, recurso, recurso_id, detalle::text AS detalle"
                + " FROM auditoria_log WHERE accion = 'PASSWORD_INICIAL' AND recurso_id = ?"
                + " ORDER BY id DESC LIMIT 1",
            id);
    assertThat(fila.get("actor_tipo")).isEqualTo("SISTEMA");
    assertThat(fila.get("usuario_id")).isNull();
    assertThat(fila.get("recurso")).isEqualTo("AUTH");
    assertThat((String) fila.get("detalle")).contains(email).doesNotContain(PASSWORD_INICIAL);
  }

  /** Variable ausente o vacía: el usuario sigue sin poder iniciar sesión. */
  @Test
  void sinVariableElUsuarioNoPuedeLoguearse() throws Exception {
    String email = crearUsuarioPendiente("ADMIN");

    assertThat(bootstrap.aplicarPasswordInicial(email, null)).isEqualTo(Resultado.SIN_VALOR);
    assertThat(bootstrap.aplicarPasswordInicial(email, "  ")).isEqualTo(Resultado.SIN_VALOR);

    assertThat(hashDe(email)).isEqualTo(Usuario.PASSWORD_SIN_DEFINIR);
    loginFallido(email, Usuario.PASSWORD_SIN_DEFINIR);
    loginFallido(email, "");
  }

  /** Contraseña más corta que app.auth.password.min-length: no se aplica y no lanza. */
  @Test
  void contrasenaCortaNoSeAplica() {
    String email = crearUsuarioPendiente("ADMIN");

    assertThat(bootstrap.aplicarPasswordInicial(email, "corta1")).isEqualTo(Resultado.INVALIDA);

    assertThat(hashDe(email)).isEqualTo(Usuario.PASSWORD_SIN_DEFINIR);
  }

  /**
   * Triangulación: una contraseña que BCrypt rechaza (más de 72 bytes) tampoco tumba el arranque.
   */
  @Test
  void contrasenaDemasiadoLargaParaBcryptNoSeAplica() {
    String email = crearUsuarioPendiente("ASISTENTE");

    assertThat(bootstrap.aplicarPasswordInicial(email, "x".repeat(80)))
        .isEqualTo(Resultado.INVALIDA);

    assertThat(hashDe(email)).isEqualTo(Usuario.PASSWORD_SIN_DEFINIR);
  }

  /** Usuario que ya definió su contraseña (hash distinto del marcador): nunca se sobrescribe. */
  @Test
  void noSobrescribeUnaContrasenaYaDefinida() {
    String hashPropio = passwordEncoder.encode("Propia-Del-Usuario-1");
    String email = crearUsuario("ADMIN", hashPropio, true);

    assertThat(bootstrap.aplicarPasswordInicial(email, PASSWORD_INICIAL))
        .isEqualTo(Resultado.NO_APLICA);

    assertThat(hashDe(email)).isEqualTo(hashPropio);
  }

  /** Triangulación: con el marcador pero sin cambio pendiente tampoco se toca. */
  @Test
  void noAplicaSiYaNoDebeCambiarPassword() {
    String email = crearUsuario("ASISTENTE", Usuario.PASSWORD_SIN_DEFINIR, false);

    assertThat(bootstrap.aplicarPasswordInicial(email, PASSWORD_INICIAL))
        .isEqualTo(Resultado.NO_APLICA);

    assertThat(hashDe(email)).isEqualTo(Usuario.PASSWORD_SIN_DEFINIR);
  }

  /** Idempotente entre reinicios: la segunda pasada no re-hashea ni vuelve a auditar. */
  @Test
  void esIdempotente() {
    String email = crearUsuarioPendiente("ADMIN");

    bootstrap.aplicarPasswordInicial(email, PASSWORD_INICIAL);
    String hashTrasPrimera = hashDe(email);
    Resultado segunda = bootstrap.aplicarPasswordInicial(email, "Otra-Clave-Distinta-1");

    assertThat(segunda).isEqualTo(Resultado.NO_APLICA);
    assertThat(hashDe(email)).isEqualTo(hashTrasPrimera);
  }

  /** Email inexistente: no hace nada. */
  @Test
  void usuarioInexistenteNoAplica() {
    String email = "nadie-" + UUID.randomUUID() + "@globalodontologia.test";

    assertThat(bootstrap.aplicarPasswordInicial(email, PASSWORD_INICIAL))
        .isEqualTo(Resultado.NO_APLICA);
  }

  private String crearUsuarioPendiente(String rol) {
    return crearUsuario(rol, Usuario.PASSWORD_SIN_DEFINIR, true);
  }

  private String crearUsuario(String rol, String hash, boolean debeCambiarPassword) {
    String email = "inicial-" + UUID.randomUUID() + "@globalodontologia.test";
    jdbc.update(
        "INSERT INTO usuario (email, password_hash, nombre, rol, activo, debe_cambiar_password)"
            + " VALUES (?, ?, 'Usuario inicial de prueba', ?::rol, TRUE, ?)",
        email,
        hash,
        rol,
        debeCambiarPassword);
    return email;
  }

  private String hashDe(String email) {
    return jdbc.queryForObject(
        "SELECT password_hash FROM usuario WHERE email = ?", String.class, email);
  }

  private boolean debeCambiarPassword(String email) {
    return Boolean.TRUE.equals(
        jdbc.queryForObject(
            "SELECT debe_cambiar_password FROM usuario WHERE email = ?", Boolean.class, email));
  }

  private MockHttpSession loginExitoso(String email, String password) throws Exception {
    MvcResult resultado =
        mockMvc
            .perform(login(email, password))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.debe_cambiar_password").value(true))
            .andReturn();
    MockHttpSession session = (MockHttpSession) resultado.getRequest().getSession(false);
    assertThat(session).isNotNull();
    return session;
  }

  private void loginFallido(String email, String password) throws Exception {
    mockMvc.perform(login(email, password)).andExpect(status().isUnauthorized());
  }

  private org.springframework.test.web.servlet.RequestBuilder login(String email, String password) {
    return post("/api/auth/login")
        .with(csrf().asHeader())
        .contentType(MediaType.APPLICATION_JSON)
        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}");
  }
}
