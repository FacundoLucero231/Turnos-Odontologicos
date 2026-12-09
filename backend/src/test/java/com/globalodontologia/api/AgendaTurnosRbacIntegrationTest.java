package com.globalodontologia.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.globalodontologia.api.SesionTestSupport.Sesion;
import com.globalodontologia.domain.Rol;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.transaction.annotation.Transactional;

/** C-10 tasks 2.1, 2.2, 7.4: RBAC de la superficie de agenda (design D2). */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AgendaTurnosRbacIntegrationTest {

  @Autowired private MockMvc mvc;
  @Autowired private ObjectMapper om;
  @Autowired private JdbcTemplate jdbc;

  private TurnosApi api;
  private Sesion admin;
  private Sesion asistente;
  private long prof;
  private long pres;
  private long pac;

  @BeforeEach
  void preparar() {
    api = new TurnosApi(mvc, om);
    admin = SesionTestSupport.sesion(jdbc, Rol.ADMIN);
    asistente = SesionTestSupport.sesion(jdbc, Rol.ASISTENTE);
    prof = TurnosApi.profesional(jdbc, admin);
    pres = TurnosApi.prestacion(jdbc, 30, true);
    pac = TurnosApi.paciente(jdbc);
  }

  private long denegadosDe(Sesion s) {
    return jdbc.queryForObject(
        "SELECT count(*) FROM auditoria_log WHERE accion = 'ACCESO_DENEGADO' AND usuario_id = ?",
        Long.class,
        s.usuarioId());
  }

  @Test
  void sinSesionLasLecturasDeAgendaSon401() throws Exception {
    api.getSinSesion("/api/turnos?fecha=2026-12-14").andExpect(status().isUnauthorized());
    api.getSinSesion("/api/turnos/prestaciones").andExpect(status().isUnauthorized());
    api.getSinSesion("/api/bloqueos").andExpect(status().isUnauthorized());
  }

  @Test
  void sinSesionCrearBloqueoEs401() throws Exception {
    mvc.perform(
            MockMvcRequestBuilders.post("/api/bloqueos")
                .with(SecurityMockMvcRequestPostProcessors.csrf().asHeader())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void adminYAsistenteLeenAgendaYCatalogo() throws Exception {
    for (Sesion s : new Sesion[] {admin, asistente}) {
      api.get(s, "/api/turnos?fecha=2026-12-14").andExpect(status().isOk());
      api.get(s, "/api/turnos/prestaciones").andExpect(status().isOk());
    }
  }

  @Test
  void asistenteNoPuedeCrearBloqueoNiLeerlosYQuedaAuditado() throws Exception {
    long antes = denegadosDe(asistente);
    api.postBloqueo(asistente, TurnosApi.bloqueo(prof, TurnosApi.LUNES, "09:00", "10:00", "x"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.codigo").value("ACCESO_DENEGADO"));
    api.get(asistente, "/api/bloqueos?fecha=" + TurnosApi.LUNES)
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.codigo").value("ACCESO_DENEGADO"));
    assertThat(denegadosDe(asistente)).isEqualTo(antes + 2);
    assertThat(
            jdbc.queryForObject(
                "SELECT count(*) FROM bloqueo_agenda WHERE profesional_id = ?", Long.class, prof))
        .isZero();
  }

  @Test
  void adminSiPuedeCrearYListarBloqueos() throws Exception {
    api.postBloqueo(admin, TurnosApi.bloqueo(prof, TurnosApi.LUNES, "09:00", "10:00", "x"))
        .andExpect(status().isCreated());
    api.get(admin, "/api/bloqueos?fecha=" + TurnosApi.LUNES + "&profesional_id=" + prof)
        .andExpect(status().isOk());
  }

  @Test
  void asistenteConSobreturnoEs403SinCrearElTurnoYAuditaElIntento() throws Exception {
    long antes = denegadosDe(asistente);
    Map<String, Object> c = TurnosApi.cuerpo(pac, prof, pres, TurnosApi.lunes("20:00:00"));
    c.put("sobreturno", true);
    api.post(asistente, c)
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.codigo").value("ACCESO_DENEGADO"));
    assertThat(denegadosDe(asistente)).isEqualTo(antes + 1);
    assertThat(
            jdbc.queryForObject(
                "SELECT count(*) FROM turno WHERE clave_externa = ?",
                Long.class,
                c.get("clave_externa")))
        .isZero();
  }

  @Test
  void asistenteConSobreturnoFalseCreaNormalmente() throws Exception {
    Map<String, Object> c = TurnosApi.cuerpo(pac, prof, pres, TurnosApi.lunes("10:00:00"));
    c.put("sobreturno", false);
    api.post(asistente, c).andExpect(status().isCreated());
  }

  @Test
  void asistenteNoPuedeEscribirPrestacionesDeConfiguracion() throws Exception {
    mvc.perform(
            MockMvcRequestBuilders.post("/api/prestaciones")
                .session(asistente.http())
                .with(SecurityMockMvcRequestPostProcessors.csrf().asHeader())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"nombre\":\"X\",\"duracion_min\":30}"))
        .andExpect(status().isForbidden());
  }

  @Test
  void asistenteSiLeeElCatalogoPeroLoLeeDesdeTurnos() throws Exception {
    api.get(asistente, "/api/turnos/prestaciones")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0].duracion_min").isNumber());
  }
}
