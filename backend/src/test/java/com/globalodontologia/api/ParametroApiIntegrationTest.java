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
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** Tareas 4.2-4.3 (spec agenda-config «Parámetros vigentes legibles» y «Escritura por clave»). */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@TestPropertySource(properties = "app.auth.rate-limit.max-attempts=1000")
class ParametroApiIntegrationTest {

  private static final String ANTICIPACION = "agenda.anticipacion_minima_horas";

  @Autowired private MockMvc mockMvc;
  @Autowired private ObjectMapper json;
  @Autowired private JdbcTemplate jdbc;

  private ConfigApi api;
  private Sesion admin;

  @BeforeEach
  void preparar() {
    api = new ConfigApi(mockMvc, json);
    admin = SesionTestSupport.sesion(jdbc, Rol.ADMIN);
  }

  private long filasDe(String clave) {
    return jdbc.queryForObject("SELECT count(*) FROM parametro WHERE clave = ?", Long.class, clave);
  }

  private long vigentesDe(String clave) {
    return jdbc.queryForObject(
        "SELECT count(*) FROM parametro WHERE clave = ? AND vigente", Long.class, clave);
  }

  @Test
  void getDevuelveLasSeisClavesOperativasDelSeedYNoElConsentimiento() throws Exception {
    JsonNode mapa = api.leer(api.get(admin, "/api/parametros").andExpect(status().isOk()));
    for (String clave :
        List.of(
            ANTICIPACION,
            "agenda.ventana_cancelacion_horas",
            "agenda.tolerancia_gracia_minutos",
            "agenda.cierre_caja_hora",
            "recordatorio.primer_aviso_horas",
            "recordatorio.segundo_aviso_horas")) {
      assertThat(mapa.has(clave)).as(clave).isTrue();
    }
    assertThat(mapa.has("consentimiento.ley_25326")).isFalse();
  }

  @Test
  void putCreaVersionNuevaVigenteYDejaLaAnteriorSinVigencia() throws Exception {
    long antes = filasDe(ANTICIPACION);
    api.put(admin, "/api/parametros/" + ANTICIPACION, Map.of("valor", "4"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.clave").value(ANTICIPACION))
        .andExpect(jsonPath("$.valor").value("4"));

    assertThat(filasDe(ANTICIPACION)).isEqualTo(antes + 1);
    assertThat(vigentesDe(ANTICIPACION)).isEqualTo(1);
    String vigente =
        jdbc.queryForObject(
            "SELECT valor FROM parametro WHERE clave = ? AND vigente", String.class, ANTICIPACION);
    assertThat(vigente).isEqualTo("4");
    JsonNode mapa = api.leer(api.get(admin, "/api/parametros").andExpect(status().isOk()));
    assertThat(mapa.get(ANTICIPACION).asText()).isEqualTo("4");

    // segunda escritura: nueva versión otra vez, una sola vigente
    api.put(admin, "/api/parametros/" + ANTICIPACION, Map.of("valor", "6"))
        .andExpect(status().isOk());
    assertThat(filasDe(ANTICIPACION)).isEqualTo(antes + 2);
    assertThat(vigentesDe(ANTICIPACION)).isEqualTo(1);
    assertThat(api.leer(api.get(admin, "/api/parametros")).get(ANTICIPACION).asText())
        .isEqualTo("6");
  }

  @Test
  void claveDesconocidaOConsentimientoEs404SinFilas() throws Exception {
    long total = jdbc.queryForObject("SELECT count(*) FROM parametro", Long.class);
    api.put(admin, "/api/parametros/agenda.inexistente", Map.of("valor", "1"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.codigo").value("CONFIGURACION_NO_ENCONTRADA"));
    api.put(admin, "/api/parametros/consentimiento.ley_25326", Map.of("valor", "otro texto"))
        .andExpect(status().isNotFound());
    assertThat(jdbc.queryForObject("SELECT count(*) FROM parametro", Long.class)).isEqualTo(total);
  }

  @Test
  void valoresInvalidosEs400YConservaElVigente() throws Exception {
    String previo =
        jdbc.queryForObject(
            "SELECT valor FROM parametro WHERE clave = ? AND vigente", String.class, ANTICIPACION);
    for (String malo : List.of("-1", "abc", "", "1.5")) {
      api.put(admin, "/api/parametros/" + ANTICIPACION, Map.of("valor", malo))
          .andExpect(status().isBadRequest())
          .andExpect(jsonPath("$.codigo").value("CONFIGURACION_INVALIDA"));
    }
    api.put(admin, "/api/parametros/agenda.cierre_caja_hora", Map.of("valor", "25:00"))
        .andExpect(status().isBadRequest());
    api.put(
            admin,
            "/api/parametros/" + ANTICIPACION,
            java.util.Collections.singletonMap("valor", null))
        .andExpect(status().isBadRequest());
    String despues =
        jdbc.queryForObject(
            "SELECT valor FROM parametro WHERE clave = ? AND vigente", String.class, ANTICIPACION);
    assertThat(despues).isEqualTo(previo);
  }

  @Test
  void cierreDeCajaValidoSeAceptaYAuditaClaveYVersion() throws Exception {
    api.put(admin, "/api/parametros/agenda.cierre_caja_hora", Map.of("valor", "20:30"))
        .andExpect(status().isOk());
    String detalle =
        jdbc.queryForObject(
            "SELECT detalle::text FROM auditoria_log WHERE accion = 'CONFIG_EDITA'"
                + " AND recurso = 'parametro' AND usuario_id = ?",
            String.class,
            admin.usuarioId());
    JsonNode d = json.readTree(detalle);
    assertThat(d.get("clave").asText()).isEqualTo("agenda.cierre_caja_hora");
    assertThat(d.get("version").asInt()).isGreaterThanOrEqualTo(2);
  }

  @Test
  void escrituraRechazadaNoAudita() throws Exception {
    api.put(admin, "/api/parametros/" + ANTICIPACION, Map.of("valor", "xx"))
        .andExpect(status().isBadRequest());
    Long filas =
        jdbc.queryForObject(
            "SELECT count(*) FROM auditoria_log WHERE accion = 'CONFIG_EDITA' AND usuario_id = ?",
            Long.class,
            admin.usuarioId());
    assertThat(filas).isZero();
  }
}
