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

/** C-10 tasks 4.1/4.2: horario, bloqueo y sobreturno (design D8) al crear. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class TurnoDisponibilidadCreacionIntegrationTest {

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

  private Map<String, Object> turno(String hora, Boolean sobreturno) {
    Map<String, Object> c = TurnosApi.cuerpo(pac, prof, pres30, TurnosApi.lunes(hora));
    if (sobreturno != null) {
      c.put("sobreturno", sobreturno);
    }
    return c;
  }

  @Test
  void sinFlagFueraDeHorarioSigueSiendo409() throws Exception {
    api.post(admin, turno("20:00:00", null))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.codigo").value("FUERA_DE_HORARIO"));
    api.post(admin, turno("20:00:00", false))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.codigo").value("FUERA_DE_HORARIO"));
  }

  @Test
  void adminConSobreturnoFueraDeHorarioCreaYLoMarca() throws Exception {
    Map<String, Object> c = turno("20:00:00", true);
    var r =
        api.leer(
            api.post(admin, c)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sobreturno").value(true)));
    assertThat(
            jdbc.queryForObject(
                "SELECT sobreturno FROM turno WHERE id = ?", Boolean.class, r.get("id").asLong()))
        .isTrue();
  }

  @Test
  void adminConSobreturnoDentroDeUnBloqueoCrea() throws Exception {
    jdbc.update(
        "INSERT INTO bloqueo_agenda (profesional_id, fecha, hora_inicio, hora_fin)"
            + " VALUES (?, DATE '2026-12-14', TIME '09:00', TIME '13:00')",
        prof);
    api.post(admin, turno("10:00:00", null))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.codigo").value("TURNO_EN_BLOQUEO"));
    api.post(admin, turno("10:00:00", true))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.sobreturno").value(true));
  }

  @Test
  void sobreturnoNoSalteaElAntiSolapamiento() throws Exception {
    api.post(admin, turno("10:00:00", null)).andExpect(status().isCreated());
    api.post(admin, turno("10:15:00", true))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.codigo").value("TURNO_SOLAPADO"))
        .andExpect(jsonPath("$.conflicto.id").isNumber());
  }

  @Test
  void sobreturnoQuedaAuditadoEnElDetalleDelAlta() throws Exception {
    long id = api.leer(api.post(admin, turno("20:00:00", true))).get("id").asLong();
    String detalle =
        jdbc.queryForObject(
            "SELECT detalle::text FROM auditoria_log WHERE accion = 'TURNO_ALTA'"
                + " AND recurso_id = ?",
            String.class,
            id);
    assertThat(detalle).contains("\"sobreturno\": true");
  }

  @Test
  void altaNormalNoLlevaSobreturnoEnElDetalle() throws Exception {
    long id = api.leer(api.post(admin, turno("10:00:00", null))).get("id").asLong();
    String detalle =
        jdbc.queryForObject(
            "SELECT detalle::text FROM auditoria_log WHERE accion = 'TURNO_ALTA'"
                + " AND recurso_id = ?",
            String.class,
            id);
    assertThat(detalle).doesNotContain("sobreturno");
  }

  @Test
  void asistenteConSobreturnoEs403() throws Exception {
    api.post(asistente, turno("20:00:00", true))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.codigo").value("ACCESO_DENEGADO"));
  }
}
