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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** C-10 tasks 4.3/4.4: bloqueos de agenda (solo ADMIN). */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class BloqueoApiIntegrationTest {

  @Autowired private MockMvc mvc;
  @Autowired private ObjectMapper om;
  @Autowired private JdbcTemplate jdbc;

  private TurnosApi api;
  private Sesion admin;
  private Sesion asistente;
  private long prof;
  private long pres30;
  private long pac;

  @BeforeEach
  void preparar() {
    api = new TurnosApi(mvc, om);
    admin = SesionTestSupport.sesion(jdbc, Rol.ADMIN);
    asistente = SesionTestSupport.sesion(jdbc, Rol.ASISTENTE);
    prof = TurnosApi.profesional(jdbc, admin);
    pres30 = TurnosApi.prestacion(jdbc, 30, true);
    pac = TurnosApi.paciente(jdbc);
  }

  private long bloqueos() {
    return jdbc.queryForObject(
        "SELECT count(*) FROM bloqueo_agenda WHERE profesional_id = ?", Long.class, prof);
  }

  @Test
  void adminCreaBloqueoYQuedaAuditado() throws Exception {
    var r =
        api.leer(
            api.postBloqueo(
                    admin, TurnosApi.bloqueo(prof, "2026-12-25", "09:00", "13:00", "Feriado"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.profesional_id").value(prof))
                .andExpect(jsonPath("$.fecha").value("2026-12-25"))
                .andExpect(jsonPath("$.hora_inicio").value("09:00"))
                .andExpect(jsonPath("$.hora_fin").value("13:00"))
                .andExpect(jsonPath("$.motivo").value("Feriado")));
    long id = r.get("id").asLong();
    Map<String, Object> fila =
        jdbc.queryForMap(
            "SELECT usuario_id, recurso, detalle::text AS detalle FROM auditoria_log"
                + " WHERE accion = 'BLOQUEO_ALTA' AND recurso_id = ?",
            id);
    assertThat(fila.get("usuario_id")).isEqualTo(admin.usuarioId());
    assertThat(fila.get("recurso")).isEqualTo("bloqueo_agenda");
    assertThat((String) fila.get("detalle")).contains("Feriado").contains("2026-12-25");
    assertThat(
            jdbc.queryForObject(
                "SELECT creado_por FROM bloqueo_agenda WHERE id = ?", Long.class, id))
        .isEqualTo(admin.usuarioId());
  }

  @Test
  void horaFinMenorOIgualEs400YNoCreaNada() throws Exception {
    api.postBloqueo(admin, TurnosApi.bloqueo(prof, "2026-12-25", "13:00", "09:00", "x"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.codigo").value("DATOS_INVALIDOS"));
    api.postBloqueo(admin, TurnosApi.bloqueo(prof, "2026-12-25", "09:00", "09:00", "x"))
        .andExpect(status().isBadRequest());
    assertThat(bloqueos()).isZero();
    assertThat(
            jdbc.queryForObject(
                "SELECT count(*) FROM auditoria_log WHERE accion = 'BLOQUEO_ALTA'"
                    + " AND usuario_id = ?",
                Long.class,
                admin.usuarioId()))
        .isZero();
  }

  @Test
  void camposObligatoriosOMalFormadosSon400() throws Exception {
    Map<String, Object> c = TurnosApi.bloqueo(prof, "no-es-fecha", "9am", "10:00", null);
    c.remove("profesional_id");
    api.postBloqueo(admin, c)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.campos").isArray());
  }

  @Test
  void profesionalInexistenteEs404() throws Exception {
    api.postBloqueo(admin, TurnosApi.bloqueo(-5, "2026-12-25", "09:00", "10:00", "x"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.codigo").value("PROFESIONAL_NO_ENCONTRADO"));
  }

  @Test
  void listaFiltraPorFechaYProfesional() throws Exception {
    api.postBloqueo(admin, TurnosApi.bloqueo(prof, "2026-12-25", "09:00", "10:00", "a"))
        .andExpect(status().isCreated());
    api.postBloqueo(admin, TurnosApi.bloqueo(prof, "2026-12-26", "09:00", "10:00", "b"))
        .andExpect(status().isCreated());
    api.get(admin, "/api/bloqueos?fecha=2026-12-25&profesional_id=" + prof)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(1))
        .andExpect(jsonPath("$[0].motivo").value("a"));
    api.get(admin, "/api/bloqueos?profesional_id=" + prof)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(2));
    api.get(admin, "/api/bloqueos?fecha=basura").andExpect(status().isBadRequest());
  }

  @Test
  void bloqueoNoTocaTurnosExistentesPeroImpideNuevos() throws Exception {
    long turnoId = api.crear(admin, pac, prof, pres30, "10:00:00");
    api.postBloqueo(admin, TurnosApi.bloqueo(prof, TurnosApi.LUNES, "09:00", "13:00", "Curso"))
        .andExpect(status().isCreated());
    assertThat(
            jdbc.queryForObject(
                "SELECT estado::text FROM turno WHERE id = ?", String.class, turnoId))
        .isEqualTo("RESERVADO");
    api.post(admin, TurnosApi.cuerpo(pac, prof, pres30, TurnosApi.lunes("11:00:00")))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.codigo").value("TURNO_EN_BLOQUEO"));
  }
}
