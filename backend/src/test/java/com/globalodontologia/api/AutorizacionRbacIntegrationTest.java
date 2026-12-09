package com.globalodontologia.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.globalodontologia.domain.Rol;
import com.globalodontologia.domain.UsuarioSesion;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultMatcher;
import org.springframework.transaction.annotation.Transactional;

/**
 * Verificación de la tarea 4.2 (spec auth-rbac «Autorización rol→permisos con denegación por
 * defecto» y «Matriz de exactamente 3 actores», design D3): el filtro consume la matriz y
 *
 * <ul>
 *   <li>responde 403 (ProblemDetail {@code ACCESO_DENEGADO}) ante un recurso/acción fuera de la
 *       matriz <b>sin ejecutar la operación</b> (el 404 del dispatcher nunca llega);
 *   <li>responde 403 ante un rol de sesión no soportado ({@code ROLE_PACIENTE} u otro);
 *   <li>responde 403 cuando la celda del rol está en X (RN-24: asistente → caja);
 *   <li>no interviene (no 403) cuando el recurso está permitido para el rol.
 * </ul>
 *
 * <p>La barrera 428 (tarea 3.1) exige {@code debe_cambiar_password = false} para llegar al filtro:
 * el {@code login()} de este test baja el flag del admin sembrado (rollback por
 * {@code @Transactional}).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@TestPropertySource(properties = "app.auth.rate-limit.max-attempts=1000")
class AutorizacionRbacIntegrationTest {

  private static final String PASSWORD_ADMIN = UsuarioTestSupport.PASSWORD;

  @Autowired private MockMvc mockMvc;
  @Autowired private JdbcTemplate jdbcTemplate;

  /** Scenario «Recurso fuera de la matriz»: 403 antes de que el dispatcher ejecute la operación. */
  @Test
  void recursoFueraDeLaMatrizResponde403SinEjecutarLaOperacion() throws Exception {
    MockHttpSession session = login(UsuarioTestSupport.crearAdmin(jdbcTemplate, false));

    // Si el filtro no estuviera, el dispatcher respondería 404 (no existe el endpoint): el 403
    // prueba que la denegación ocurre antes de ejecutar cualquier lógica.
    mockMvc
        .perform(get("/api/sistema-inexistente").session(session))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.codigo").value("ACCESO_DENEGADO"));
  }

  /** Scenario «Recurso permitido para el rol»: el filtro no interviene (no responde 403). */
  @Test
  void recursoPermitidoNoResponde403() throws Exception {
    MockHttpSession session = login(UsuarioTestSupport.crearAdmin(jdbcTemplate, false));

    // /api/turnos resuelve TURNO+LEER y el ADMIN tiene R: el filtro deja pasar (la respuesta la
    // da el controlador real de C-10, no el RBAC) — jamás 401/403/428.
    mockMvc.perform(get("/api/turnos").session(session)).andExpect(noLoBloqueaElAcceso());

    // La allowlist de autenticación (D3) no pasa por RBAC: /api/auth/me responde 200.
    mockMvc.perform(get("/api/auth/me").session(session)).andExpect(status().isOk());
  }

  /** RN-24 / regla dura 5: MovimientoCaja tiene X para el Asistente ⇒ 403 en cualquier acción. */
  @Test
  void asistenteSinPermisoDeCajaResponde403() throws Exception {
    String emailAsistente = crearAsistente();
    MockHttpSession session = login(emailAsistente);

    mockMvc
        .perform(get("/api/caja/movimientos").session(session))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.codigo").value("ACCESO_DENEGADO"));
  }

  /** Scenario «Asistente intenta acceder a caja» + recurso permitido: ficha/turno sí pasan. */
  @Test
  void asistenteEnRecursoPermitidoNoResponde403() throws Exception {
    String emailAsistente = crearAsistente();
    MockHttpSession session = login(emailAsistente);

    mockMvc.perform(get("/api/fichas/1").session(session)).andExpect(status().isNotFound());
    mockMvc.perform(get("/api/turnos").session(session)).andExpect(noLoBloqueaElAcceso());
  }

  /** Scenario «Rol no soportado»: una sesión con rol fuera de {ADMIN, ASISTENTE} ⇒ 403. */
  @Test
  void rolNoSoportadoEnSesionResponde403() throws Exception {
    MockHttpSession session = sesionConAutoridad("ROLE_PACIENTE");

    mockMvc
        .perform(get("/api/turnos").session(session))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.codigo").value("ACCESO_DENEGADO"));

    MockHttpSession sessionDesconocido = sesionConAutoridad("ROLE_RECEPCIONISTA");
    mockMvc
        .perform(get("/api/turnos").session(sessionDesconocido))
        .andExpect(status().isForbidden());
  }

  /**
   * Scenario «Intento denegado sobre recurso sensible» (tarea 4.3): todo 403 deja fila en {@code
   * auditoria_log} con el recurso, el actor y la ruta intentada.
   */
  @Test
  void intentoDenegadoSobreRecursoSensibleRegistraAuditoria() throws Exception {
    String emailAsistente = crearAsistente();
    Long idAsistente =
        jdbcTemplate.queryForObject(
            "SELECT id FROM usuario WHERE email = ?", Long.class, emailAsistente);
    MockHttpSession session = login(emailAsistente);

    mockMvc
        .perform(get("/api/caja/movimientos").session(session))
        .andExpect(status().isForbidden());

    Map<String, Object> fila = ultimaDenegacion(emailAsistente);
    assertThat(fila.get("usuario_id")).isEqualTo(idAsistente);
    assertThat(fila.get("actor_tipo")).isEqualTo("USUARIO");
    assertThat(fila.get("recurso")).isEqualTo("MOVIMIENTO_CAJA");
    assertThat(String.valueOf(fila.get("detalle"))).contains("/api/caja/movimientos");
  }

  /** Triangulación: el rol desconocido en sesión también queda auditado con su 403. */
  @Test
  void rolNoSoportadoTambienRegistraAuditoria() throws Exception {
    MockHttpSession session = sesionConAutoridad("ROLE_RECEPCIONISTA");

    mockMvc.perform(get("/api/turnos").session(session)).andExpect(status().isForbidden());

    Map<String, Object> fila = ultimaDenegacion("forjado@consultorio.local");
    assertThat(fila.get("usuario_id")).isEqualTo(1L);
    assertThat(fila.get("recurso")).isEqualTo("TURNO");
    assertThat(String.valueOf(fila.get("detalle"))).contains("/api/turnos");
  }

  /** El filtro RBAC/barreras no intervino: ni 401, ni 403, ni 428 (la respuesta es del recurso). */
  private static ResultMatcher noLoBloqueaElAcceso() {
    return result -> assertThat(result.getResponse().getStatus()).isNotIn(401, 403, 428);
  }

  /** Última fila de acceso denegado registrada para el email dado. */
  private Map<String, Object> ultimaDenegacion(String email) {
    return jdbcTemplate.queryForMap(
        "SELECT usuario_id, actor_tipo, accion, recurso, detalle FROM auditoria_log "
            + "WHERE accion = 'ACCESO_DENEGADO' AND detalle->>'email' = ? ORDER BY id DESC LIMIT 1",
        email);
  }

  /** Sesión forjada con una autoridad arbitraria (sin pasar por login). */
  private MockHttpSession sesionConAutoridad(String autoridad) {
    MockHttpSession session = new MockHttpSession();
    SecurityContext contexto = SecurityContextHolder.createEmptyContext();
    UsuarioSesion principal = new UsuarioSesion(1L, "forjado@consultorio.local", Rol.ADMIN, false);
    contexto.setAuthentication(
        new UsernamePasswordAuthenticationToken(
            principal, null, List.of(new SimpleGrantedAuthority(autoridad))));
    session.setAttribute("SPRING_SECURITY_CONTEXT", contexto);
    return session;
  }

  /** Login con el flag de cambio ya bajado (barrera 428) y devuelve la sesión. */
  private MockHttpSession login(String email) throws Exception {
    jdbcTemplate.update("UPDATE usuario SET debe_cambiar_password = FALSE WHERE email = ?", email);
    MvcResult resultado =
        mockMvc
            .perform(
                org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(
                        "/api/auth/login")
                    .with(csrf().asHeader())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        "{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD_ADMIN + "\"}"))
            .andExpect(status().isOk())
            .andReturn();
    MockHttpSession session = (MockHttpSession) resultado.getRequest().getSession(false);
    assertThat(session).isNotNull();
    return session;
  }

  /** Asistente propio con la contraseña conocida (rollback automático al terminar). */
  private String crearAsistente() {
    return UsuarioTestSupport.crearUsuario(jdbcTemplate, "ASISTENTE", true, false);
  }
}
