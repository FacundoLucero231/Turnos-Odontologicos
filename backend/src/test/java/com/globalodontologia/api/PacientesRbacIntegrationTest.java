package com.globalodontologia.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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

/** Tarea 6.1 (design D7/D13): RBAC del recurso PACIENTE sobre {@code /api/pacientes}. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@TestPropertySource(properties = "app.auth.rate-limit.max-attempts=1000")
class PacientesRbacIntegrationTest {

  /**
   * Término sin coincidencias: evita leer/descifrar filas preexistentes de la base de desarrollo.
   */
  private static final String TERMINO_SIN_COINCIDENCIAS = "zzqx-rbac-sin-coincidencias";

  @Autowired private MockMvc mockMvc;
  @Autowired private JdbcTemplate jdbc;

  private long denegacionesDe(long usuarioId) {
    return jdbc.queryForObject(
        "SELECT count(*) FROM auditoria_log WHERE accion = 'ACCESO_DENEGADO' AND usuario_id = ?"
            + " AND recurso = 'PACIENTE'",
        Long.class,
        usuarioId);
  }

  @Test
  void sinSesionResponde401() throws Exception {
    mockMvc.perform(get("/api/pacientes")).andExpect(status().isUnauthorized());
  }

  @Test
  void asistenteNoPuedeDarDeBaja() throws Exception {
    Sesion asistente = SesionTestSupport.sesion(jdbc, Rol.ASISTENTE);
    mockMvc
        .perform(delete("/api/pacientes/1").session(asistente.http()).with(csrf().asHeader()))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.codigo").value("ACCESO_DENEGADO"));
    assertThat(denegacionesDe(asistente.usuarioId())).isEqualTo(1);
  }

  @Test
  void asistenteNoPuedeReactivarSubrutaTratadaComoEliminar() throws Exception {
    Sesion asistente = SesionTestSupport.sesion(jdbc, Rol.ASISTENTE);
    mockMvc
        .perform(
            post("/api/pacientes/1/reactivar").session(asistente.http()).with(csrf().asHeader()))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.codigo").value("ACCESO_DENEGADO"));
    assertThat(denegacionesDe(asistente.usuarioId())).isEqualTo(1);
  }

  @Test
  void adminPasaElFiltroEnBajaYReactivacion() throws Exception {
    Sesion admin = SesionTestSupport.sesion(jdbc, Rol.ADMIN);
    // El filtro deja pasar: el resultado lo decide el controller (404 por id inexistente), no 403.
    mockMvc
        .perform(delete("/api/pacientes/987654321").session(admin.http()).with(csrf().asHeader()))
        .andExpect(status().isNotFound());
    mockMvc
        .perform(
            post("/api/pacientes/987654321/reactivar")
                .session(admin.http())
                .with(csrf().asHeader()))
        .andExpect(status().isNotFound());
    assertThat(denegacionesDe(admin.usuarioId())).isZero();
  }

  @Test
  void asistenteSiPuedeLeerYDarDeAlta() throws Exception {
    Sesion asistente = SesionTestSupport.sesion(jdbc, Rol.ASISTENTE);
    mockMvc
        .perform(
            get("/api/pacientes")
                .param("buscar", TERMINO_SIN_COINCIDENCIAS)
                .session(asistente.http()))
        .andExpect(status().isOk());
    // El alta pasa el filtro: sin cuerpo válido responde 400, nunca 403.
    mockMvc
        .perform(
            post("/api/pacientes")
                .session(asistente.http())
                .with(csrf().asHeader())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
        .andExpect(status().isBadRequest());
    assertThat(denegacionesDe(asistente.usuarioId())).isZero();
  }

  @Test
  void adminPuedeLeer() throws Exception {
    Sesion admin = SesionTestSupport.sesion(jdbc, Rol.ADMIN);
    mockMvc
        .perform(
            get("/api/pacientes").param("buscar", TERMINO_SIN_COINCIDENCIAS).session(admin.http()))
        .andExpect(status().isOk());
    mockMvc
        .perform(get("/api/pacientes/consentimiento-vigente").session(admin.http()))
        .andExpect(status().isOk());
  }

  @Test
  void rolPacienteNoTieneAccesoAlRecurso() throws Exception {
    mockMvc
        .perform(
            get("/api/pacientes").session(SesionTestSupport.sesionConAutoridad("ROLE_PACIENTE")))
        .andExpect(status().isForbidden());
  }
}
