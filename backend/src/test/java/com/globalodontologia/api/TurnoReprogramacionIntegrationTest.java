package com.globalodontologia.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.globalodontologia.api.SesionTestSupport.Sesion;
import com.globalodontologia.domain.Rol;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** C-10 tasks 6.1/6.2: POST /api/turnos/{id}/reprogramar (design D7). */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class TurnoReprogramacionIntegrationTest {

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

  private Map<String, Object> destino(String hora) {
    Map<String, Object> c = new LinkedHashMap<>();
    c.put("clave_externa", "r-" + java.util.UUID.randomUUID());
    c.put("fecha_hora_inicio", TurnosApi.lunes(hora));
    return c;
  }

  private String estado(long id) {
    return jdbc.queryForObject("SELECT estado::text FROM turno WHERE id = ?", String.class, id);
  }

  private long totalTurnos() {
    return jdbc.queryForObject(
        "SELECT count(*) FROM turno WHERE profesional_id = ?", Long.class, prof);
  }

  @Test
  void reprogramaCancelandoElOriginalYEnlazandoElNuevo() throws Exception {
    long original = api.crear(admin, pac, prof, pres30, "10:00:00");
    Map<String, Object> c = destino("15:00:00");
    var nuevo =
        api.leer(
            api.reprogramar(asistente, original, c)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.turno_original_id").value(original))
                .andExpect(jsonPath("$.estado").value("RESERVADO"))
                .andExpect(jsonPath("$.fecha_hora_inicio").value("2026-12-14T15:00:00-03:00"))
                .andExpect(jsonPath("$.fecha_hora_fin").value("2026-12-14T15:30:00-03:00"))
                .andExpect(jsonPath("$.paciente.id").value(pac))
                .andExpect(jsonPath("$.duplicado").value(false)));
    long nuevoId = nuevo.get("id").asLong();
    assertThat(estado(original)).isEqualTo("CANCELADO");
    assertThat(
            jdbc.queryForObject(
                "SELECT turno_original_id FROM turno WHERE id = ?", Long.class, nuevoId))
        .isEqualTo(original);
    assertThat(
            jdbc.queryForObject(
                "SELECT detalle::text FROM auditoria_log WHERE accion = 'TURNO_ESTADO'"
                    + " AND recurso_id = ?",
                String.class,
                original))
        .contains("\"antes\": \"RESERVADO\"")
        .contains("\"despues\": \"CANCELADO\"");
    assertThat(
            jdbc.queryForObject(
                "SELECT detalle::text FROM auditoria_log WHERE accion = 'TURNO_ALTA'"
                    + " AND recurso_id = ?",
                String.class,
                nuevoId))
        .contains("\"reprogramado_de\": " + original);
  }

  @Test
  void puedeMoverseAlSolapeConSuPropioHorarioOriginal() throws Exception {
    long original = api.crear(admin, pac, prof, pres30, "10:00:00");
    api.reprogramar(admin, original, destino("10:15:00")).andExpect(status().isCreated());
    assertThat(estado(original)).isEqualTo("CANCELADO");
  }

  @Test
  void reintentoConLaMismaClaveEs200DuplicadoSinTurnosExtra() throws Exception {
    long original = api.crear(admin, pac, prof, pres30, "10:00:00");
    Map<String, Object> c = destino("15:00:00");
    long primero = api.leer(api.reprogramar(admin, original, c)).get("id").asLong();
    long antes = totalTurnos();
    api.reprogramar(admin, original, c)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.duplicado").value(true))
        .andExpect(jsonPath("$.id").value(primero));
    assertThat(totalTurnos()).isEqualTo(antes);
    assertThat(estado(original)).isEqualTo("CANCELADO");
  }

  @Test
  void originalNoActivoEs409SinCrearNada() throws Exception {
    for (String e : List.of("CANCELADO", "AUSENTE", "ATENDIDO")) {
      long original =
          api.crear(
              admin,
              pac,
              prof,
              pres30,
              e.equals("CANCELADO") ? "09:00:00" : e.equals("AUSENTE") ? "11:00:00" : "13:00:00");
      jdbc.update("UPDATE turno SET estado = ?::estado_turno WHERE id = ?", e, original);
      long antes = totalTurnos();
      api.reprogramar(admin, original, destino("16:00:00"))
          .andExpect(status().isConflict())
          .andExpect(jsonPath("$.codigo").value("TURNO_NO_REPROGRAMABLE"));
      assertThat(totalTurnos()).isEqualTo(antes);
      assertThat(estado(original)).isEqualTo(e);
    }
  }

  @Test
  void sinClaveExternaDestinoEs400() throws Exception {
    long original = api.crear(admin, pac, prof, pres30, "10:00:00");
    Map<String, Object> c = destino("15:00:00");
    c.remove("clave_externa");
    api.reprogramar(admin, original, c)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.codigo").value("CLAVE_EXTERNA_REQUERIDA"));
    assertThat(estado(original)).isEqualTo("RESERVADO");
  }

  @Test
  void originalInexistenteEs404() throws Exception {
    api.reprogramar(admin, -1, destino("15:00:00"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.codigo").value("TURNO_NO_ENCONTRADO"));
  }

  @Test
  void nuevoRangoQuePisaOtroTurnoEs409YElOriginalQuedaIntactoPorRollback() throws Exception {
    long original = api.crear(admin, pac, prof, pres30, "10:00:00");
    api.crear(admin, pac, prof, pres30, "15:00:00");
    long antes = totalTurnos();
    api.reprogramar(admin, original, destino("15:15:00"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.codigo").value("TURNO_SOLAPADO"));
    assertThat(estado(original)).isEqualTo("RESERVADO");
    assertThat(totalTurnos()).isEqualTo(antes);
    assertThat(
            jdbc.queryForObject(
                "SELECT count(*) FROM auditoria_log WHERE accion = 'TURNO_ESTADO'"
                    + " AND recurso_id = ?",
                Long.class,
                original))
        .isZero();
  }

  @Test
  void fueraDeHorarioEs409YElOriginalQuedaIntacto() throws Exception {
    long original = api.crear(admin, pac, prof, pres30, "10:00:00");
    api.reprogramar(admin, original, destino("20:00:00"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.codigo").value("FUERA_DE_HORARIO"));
    assertThat(estado(original)).isEqualTo("RESERVADO");
  }

  @Test
  void permiteCambiarDePrestacionYNotas() throws Exception {
    long original = api.crear(admin, pac, prof, pres30, "10:00:00");
    long pres60 = TurnosApi.prestacion(jdbc, 60, true);
    Map<String, Object> c = destino("15:00:00");
    c.put("prestacion_id", pres60);
    c.put("notas", "nueva");
    api.reprogramar(admin, original, c)
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.fecha_hora_fin").value("2026-12-14T16:00:00-03:00"))
        .andExpect(jsonPath("$.notas").value("nueva"));
  }

  @Test
  void fechaFaltanteOMalFormadaEs400() throws Exception {
    long original = api.crear(admin, pac, prof, pres30, "10:00:00");
    Map<String, Object> c = destino("15:00:00");
    c.put("fecha_hora_inicio", "ayer");
    api.reprogramar(admin, original, c)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.campos[0]").value("fecha_hora_inicio"));
  }
}
