package com.globalodontologia.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.globalodontologia.api.SesionTestSupport.Sesion;
import com.globalodontologia.domain.Rol;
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

/** Tarea 8.1: consentimiento versionado sellado por el servidor (design D9, RN-23). */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class PacienteConsentimientoIntegrationTest {

  @Autowired private MockMvc mvc;
  @Autowired private ObjectMapper om;
  @Autowired private JdbcTemplate jdbc;

  private PacientesApi api;
  private Sesion admin;
  private Sesion asistente;

  @BeforeEach
  void preparar() {
    api = new PacientesApi(mvc, om);
    admin = SesionTestSupport.sesion(jdbc, Rol.ADMIN);
    asistente = SesionTestSupport.sesion(jdbc, Rol.ASISTENTE);
  }

  private long eventos(String accion, long id) {
    return jdbc.queryForObject(
        "SELECT count(*) FROM auditoria_log WHERE accion = ? AND recurso = 'paciente'"
            + " AND recurso_id = ?",
        Long.class,
        accion,
        id);
  }

  private Map<String, Object> conConsentimiento(boolean valor) {
    Map<String, Object> cuerpo = PacientesApi.nuevo();
    cuerpo.put("consentimiento_datos", valor);
    return cuerpo;
  }

  @Test
  void altaConConsentimientoSellaVersionVigenteYFechaDelServidor() throws Exception {
    Map<String, Object> cuerpo = conConsentimiento(true);
    cuerpo.put("consentimiento_fecha", "2000-01-01T00:00:00Z");
    cuerpo.put("consentimiento_version", 99);
    JsonNode r =
        api.leer(
            api.post(admin, cuerpo)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.consentimiento_datos").value(true))
                .andExpect(jsonPath("$.consentimiento_version").value(1)));
    assertThat(r.get("consentimiento_fecha").asText()).doesNotStartWith("2000");
    assertThat(
            jdbc.queryForObject(
                "SELECT consentimiento_fecha >= now() - interval '1 minute' FROM paciente"
                    + " WHERE id = ?",
                Boolean.class,
                r.get("id").asLong()))
        .isTrue();
  }

  @Test
  void altaSinConsentimientoQuedaSinVersion() throws Exception {
    api.post(admin, conConsentimiento(false))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.consentimiento_datos").value(false))
        .andExpect(jsonPath("$.consentimiento_version").doesNotExist())
        .andExpect(jsonPath("$.consentimiento_fecha").doesNotExist());
    // Sin el campo tampoco bloquea el alta
    api.post(asistente, PacientesApi.nuevo()).andExpect(status().isCreated());
  }

  @Test
  void revocacionQuitaVersionYRegistraFechaDeRevocacion() throws Exception {
    long id = api.crear(admin, conConsentimiento(true));
    Map<String, Object> edicion = conConsentimiento(false);
    api.put(admin, id, edicion)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.consentimiento_datos").value(false))
        .andExpect(jsonPath("$.consentimiento_version").doesNotExist())
        .andExpect(jsonPath("$.consentimiento_fecha").isNotEmpty());
    String detalle =
        jdbc.queryForObject(
            "SELECT detalle->'consentimiento'->>'despues' FROM auditoria_log"
                + " WHERE accion = 'PACIENTE_EDITA' AND recurso_id = ?",
            String.class,
            id);
    assertThat(detalle).isEqualTo("false");
  }

  @Test
  void edicionSinCambioDeConsentimientoConservaVersionYFecha() throws Exception {
    Map<String, Object> alta = conConsentimiento(true);
    long id = api.crear(admin, alta);
    String fechaAntes =
        jdbc.queryForObject(
            "SELECT consentimiento_fecha::text FROM paciente WHERE id = ?", String.class, id);
    alta.put("telefono", "11 4444-0000");
    api.put(admin, id, alta)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.consentimiento_version").value(1));
    assertThat(
            jdbc.queryForObject(
                "SELECT consentimiento_fecha::text FROM paciente WHERE id = ?", String.class, id))
        .isEqualTo(fechaAntes);
  }

  @Test
  void sinTextoVigenteOtorgarConsentimientoEs409() throws Exception {
    jdbc.update("UPDATE parametro SET vigente = FALSE WHERE clave = 'consentimiento.ley_25326'");
    api.post(admin, conConsentimiento(true))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.codigo").value("CONSENTIMIENTO_NO_CONFIGURADO"));
    // Sin otorgar consentimiento, el alta sigue funcionando
    api.post(admin, conConsentimiento(false)).andExpect(status().isCreated());
  }

  @Test
  void consentimientoVigenteDevuelveVersionYTextoDelSeed() throws Exception {
    for (Sesion s : List.of(admin, asistente)) {
      api.get(s, "/api/pacientes/consentimiento-vigente")
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.version").value(1))
          .andExpect(jsonPath("$.texto").value(org.hamcrest.Matchers.containsString("Ley 25.326")));
    }
  }

  @Test
  void auditoriaDelAltaIncluyeElCambioDeConsentimiento() throws Exception {
    long id = api.crear(admin, conConsentimiento(true));
    Map<String, Object> fila =
        jdbc.queryForMap(
            "SELECT detalle->'consentimiento'->>'antes' AS antes,"
                + " detalle->'consentimiento'->>'despues' AS despues,"
                + " detalle->'consentimiento'->>'version' AS version FROM auditoria_log"
                + " WHERE accion = 'PACIENTE_ALTA' AND recurso_id = ?",
            id);
    assertThat(fila.get("antes")).isEqualTo("false");
    assertThat(fila.get("despues")).isEqualTo("true");
    assertThat(fila.get("version")).isEqualTo("1");
    assertThat(eventos("PACIENTE_ALTA", id)).isEqualTo(1);
  }
}
