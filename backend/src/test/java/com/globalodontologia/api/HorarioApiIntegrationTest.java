package com.globalodontologia.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.globalodontologia.api.SesionTestSupport.Sesion;
import com.globalodontologia.domain.Rol;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** Tareas 3.2-3.3 (spec agenda-config «Horarios de profesional» y «Anti-solapamiento»). */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@TestPropertySource(properties = "app.auth.rate-limit.max-attempts=1000")
class HorarioApiIntegrationTest {

  @Autowired private MockMvc mockMvc;
  @Autowired private ObjectMapper json;
  @Autowired private JdbcTemplate jdbc;

  private ConfigApi api;
  private Sesion admin;
  private long profesionalId;

  @BeforeEach
  void preparar() {
    api = new ConfigApi(mockMvc, json);
    admin = SesionTestSupport.sesion(jdbc, Rol.ADMIN);
    // Profesional propio y sin horarios: aísla el test del seed.
    profesionalId =
        jdbc.queryForObject(
            "INSERT INTO profesional (usuario_id, matricula) VALUES (?, ?) RETURNING id",
            Long.class,
            admin.usuarioId(),
            "MAT-" + UUID.randomUUID().toString().substring(0, 8));
  }

  private Map<String, Object> horario(int dia, String inicio, String fin) {
    Map<String, Object> c = new LinkedHashMap<>();
    c.put("profesional_id", profesionalId);
    c.put("dia_semana", dia);
    c.put("hora_inicio", inicio);
    c.put("hora_fin", fin);
    return c;
  }

  private long filas() {
    return jdbc.queryForObject(
        "SELECT count(*) FROM horario_profesional WHERE profesional_id = ?",
        Long.class,
        profesionalId);
  }

  private long altasAuditadas() {
    return jdbc.queryForObject(
        "SELECT count(*) FROM auditoria_log WHERE accion = 'CONFIG_ALTA'"
            + " AND recurso = 'horario_profesional' AND usuario_id = ?",
        Long.class,
        admin.usuarioId());
  }

  private long crear(Map<String, Object> cuerpo) throws Exception {
    return api.leer(api.post(admin, "/api/horarios", cuerpo).andExpect(status().isCreated()))
        .get("id")
        .asLong();
  }

  @Test
  void altaValidaDevuelve201YAuditaConUsuario() throws Exception {
    JsonNode creado =
        api.leer(
            api.post(admin, "/api/horarios", horario(1, "09:00", "13:00"))
                .andExpect(status().isCreated()));
    assertThat(creado.get("profesional_id").asLong()).isEqualTo(profesionalId);
    assertThat(creado.get("hora_inicio").asText()).startsWith("09:00");
    assertThat(creado.get("vigente_desde").isNull()).isTrue();
    assertThat(altasAuditadas()).isEqualTo(1);
  }

  @Test
  void solapamientoParcialEs409ConConflictoYSinAlta() throws Exception {
    long existente = crear(horario(1, "09:00", "12:00"));
    api.post(admin, "/api/horarios", horario(1, "10:00", "14:00"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.codigo").value("HORARIO_SOLAPADO"))
        .andExpect(jsonPath("$.conflicto[0]").value(existente));
    assertThat(filas()).isEqualTo(1);
    assertThat(altasAuditadas()).isEqualTo(1); // solo la del primero
  }

  @Test
  void solapamientoSoloPorVigenciaEs409PeroVigenciasDisjuntasSon201() throws Exception {
    Map<String, Object> enero = horario(2, "09:00", "13:00");
    enero.put("vigente_desde", "2027-01-01");
    enero.put("vigente_hasta", "2027-01-31");
    crear(enero);

    Map<String, Object> solapaFechas = horario(2, "09:00", "13:00");
    solapaFechas.put("vigente_desde", "2027-01-31");
    solapaFechas.put("vigente_hasta", "2027-02-28");
    api.post(admin, "/api/horarios", solapaFechas)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.codigo").value("HORARIO_SOLAPADO"));

    Map<String, Object> febrero = horario(2, "10:00", "13:00");
    febrero.put("vigente_desde", "2027-02-01");
    crear(febrero);
    assertThat(filas()).isEqualTo(2);

    // vigencia abierta (NULL) solapa con ambas
    api.post(admin, "/api/horarios", horario(2, "11:00", "12:00")).andExpect(status().isConflict());
  }

  @Test
  void contiguosYDiaDistintoSon201() throws Exception {
    crear(horario(1, "09:00", "12:00"));
    crear(horario(1, "12:00", "14:00"));
    crear(horario(6, "09:00", "12:00"));
    assertThat(filas()).isEqualTo(3);
  }

  @Test
  void rangoOdiaInvalidoEs400() throws Exception {
    api.post(admin, "/api/horarios", horario(1, "13:00", "13:00"))
        .andExpect(status().isBadRequest());
    api.post(admin, "/api/horarios", horario(1, "14:00", "09:00"))
        .andExpect(status().isBadRequest());
    api.post(admin, "/api/horarios", horario(7, "09:00", "13:00"))
        .andExpect(status().isBadRequest());
    api.post(admin, "/api/horarios", horario(-1, "09:00", "13:00"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.codigo").value("CONFIGURACION_INVALIDA"));
    api.post(admin, "/api/horarios", horario(1, "9h", "13:00")).andExpect(status().isBadRequest());
    assertThat(filas()).isZero();
  }

  @Test
  void profesionalInexistenteEs404() throws Exception {
    Map<String, Object> c = horario(1, "09:00", "13:00");
    c.put("profesional_id", 999999999L);
    api.post(admin, "/api/horarios", c)
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.codigo").value("CONFIGURACION_NO_ENCONTRADA"));
  }

  @Test
  void reenvioDuplicadoExactoEs409ConUnaSolaFila() throws Exception {
    crear(horario(3, "09:00", "13:00"));
    api.post(admin, "/api/horarios", horario(3, "09:00", "13:00"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.codigo").value("HORARIO_SOLAPADO"));
    assertThat(filas()).isEqualTo(1);
  }

  @Test
  void edicionSeExcluyeASiMismaPeroNoAdmiteSolaparConOtro() throws Exception {
    long a = crear(horario(1, "09:00", "12:00"));
    crear(horario(1, "13:00", "16:00"));

    // ampliar A dentro de su propio rango previo: no es conflicto consigo mismo
    api.put(admin, "/api/horarios/" + a, horario(1, "08:00", "12:30"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.hora_fin").value(org.hamcrest.Matchers.startsWith("12:30")));

    // ampliar A hasta pisar al otro: 409 y A queda intacto
    api.put(admin, "/api/horarios/" + a, horario(1, "08:00", "14:00"))
        .andExpect(status().isConflict());
    String fin =
        jdbc.queryForObject(
            "SELECT hora_fin::text FROM horario_profesional WHERE id = ?", String.class, a);
    assertThat(fin).startsWith("12:30");

    String detalle =
        jdbc.queryForObject(
            "SELECT detalle::text FROM auditoria_log WHERE accion = 'CONFIG_EDITA'"
                + " AND recurso = 'horario_profesional' AND recurso_id = ?",
            String.class,
            a);
    assertThat(json.readTree(detalle).has("antes")).isTrue();
  }

  @Test
  void putInexistenteEs404() throws Exception {
    api.put(admin, "/api/horarios/999999999", horario(1, "09:00", "13:00"))
        .andExpect(status().isNotFound());
  }

  @Test
  void lecturaFiltradaPorProfesionalSoloDevuelveLosSuyos() throws Exception {
    crear(horario(1, "09:00", "12:00"));
    crear(horario(2, "09:00", "12:00"));
    JsonNode lista =
        api.leer(
            api.get(admin, "/api/horarios?profesional_id=" + profesionalId)
                .andExpect(status().isOk()));
    assertThat(lista.size()).isEqualTo(2);
    lista.forEach(n -> assertThat(n.get("profesional_id").asLong()).isEqualTo(profesionalId));
    JsonNode todos = api.leer(api.get(admin, "/api/horarios").andExpect(status().isOk()));
    assertThat(todos.size()).isGreaterThanOrEqualTo(2);
  }
}
