package com.globalodontologia.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.globalodontologia.api.SesionTestSupport.Sesion;
import com.globalodontologia.domain.Rol;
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
 * Tareas 1.1/1.2 (spec agenda-config «Escritura de configuración exclusiva del ADMIN», design D3):
 * las tres familias de rutas se autorizan contra CONFIGURACION; la lectura del catálogo de
 * prestaciones se ampara en TURNO (decisión 2026-12-06: ADMIN y ASISTENTE leen).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@TestPropertySource(properties = "app.auth.rate-limit.max-attempts=1000")
class ConfiguracionRbacIntegrationTest {

  @Autowired private MockMvc mockMvc;
  @Autowired private JdbcTemplate jdbc;

  private long denegaciones(long usuarioId, String recurso) {
    return jdbc.queryForObject(
        "SELECT count(*) FROM auditoria_log WHERE accion = 'ACCESO_DENEGADO' AND usuario_id = ?"
            + " AND recurso = ?",
        Long.class,
        usuarioId,
        recurso);
  }

  @Test
  void asistenteNoLeeParametros() throws Exception {
    Sesion asistente = SesionTestSupport.sesion(jdbc, Rol.ASISTENTE);
    mockMvc
        .perform(get("/api/parametros").session(asistente.http()))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.codigo").value("ACCESO_DENEGADO"));
    assertThat(denegaciones(asistente.usuarioId(), "CONFIGURACION")).isEqualTo(1);
  }

  @Test
  void asistenteNoEscribePrestacionesNiHorarios() throws Exception {
    Sesion asistente = SesionTestSupport.sesion(jdbc, Rol.ASISTENTE);
    mockMvc
        .perform(
            post("/api/prestaciones")
                .session(asistente.http())
                .with(csrf().asHeader())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.codigo").value("ACCESO_DENEGADO"));
    mockMvc
        .perform(
            put("/api/prestaciones/1")
                .session(asistente.http())
                .with(csrf().asHeader())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
        .andExpect(status().isForbidden());
    mockMvc
        .perform(
            post("/api/horarios")
                .session(asistente.http())
                .with(csrf().asHeader())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
        .andExpect(status().isForbidden());
    mockMvc
        .perform(get("/api/horarios").session(asistente.http()))
        .andExpect(status().isForbidden());
    assertThat(denegaciones(asistente.usuarioId(), "CONFIGURACION")).isEqualTo(4);
  }

  @Test
  void asistenteLeeElCatalogoDePrestacionesPorDecision20261206() throws Exception {
    Sesion asistente = SesionTestSupport.sesion(jdbc, Rol.ASISTENTE);
    int estado =
        mockMvc
            .perform(get("/api/prestaciones").session(asistente.http()))
            .andReturn()
            .getResponse()
            .getStatus();
    assertThat(estado).isNotEqualTo(403);
    assertThat(denegaciones(asistente.usuarioId(), "TURNO")).isZero();
  }

  @Test
  void sinSesionResponde401() throws Exception {
    mockMvc.perform(get("/api/prestaciones")).andExpect(status().isUnauthorized());
    mockMvc.perform(get("/api/horarios")).andExpect(status().isUnauthorized());
    mockMvc.perform(get("/api/parametros")).andExpect(status().isUnauthorized());
  }

  @Test
  void adminSuperaElFiltroEnLasTresFamilias() throws Exception {
    Sesion admin = SesionTestSupport.sesion(jdbc, Rol.ADMIN);
    for (String ruta : new String[] {"/api/prestaciones", "/api/horarios", "/api/parametros"}) {
      int estado =
          mockMvc.perform(get(ruta).session(admin.http())).andReturn().getResponse().getStatus();
      assertThat(estado).as(ruta).isNotEqualTo(403);
    }
  }
}
