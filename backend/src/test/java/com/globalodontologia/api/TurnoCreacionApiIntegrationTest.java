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

/** C-10 tramo mínimo (tasks 3.2, 3.4, 3.5, 4.1): creación, idempotencia, solapamiento, horario. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class TurnoCreacionApiIntegrationTest {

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

  private Map<String, Object> turno(String hora) {
    return TurnosApi.cuerpo(pac, prof, pres30, TurnosApi.lunes(hora));
  }

  private long filas(String clave) {
    return jdbc.queryForObject(
        "SELECT count(*) FROM turno WHERE clave_externa = ?", Long.class, clave);
  }

  @Test
  void creaTurnoReservadoConFinDerivadoDeLaPrestacion() throws Exception {
    Map<String, Object> c = turno("10:00:00");
    api.post(admin, c)
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.id").isNumber())
        .andExpect(jsonPath("$.estado").value("RESERVADO"))
        .andExpect(jsonPath("$.origen").value("ADMIN"))
        .andExpect(jsonPath("$.duplicado").value(false))
        .andExpect(jsonPath("$.fecha_hora_inicio").value("2026-12-14T10:00:00-03:00"))
        .andExpect(jsonPath("$.fecha_hora_fin").value("2026-12-14T10:30:00-03:00"))
        .andExpect(jsonPath("$.paciente.id").value(pac))
        .andExpect(jsonPath("$.prestacion.duracion_min").value(30));
    assertThat(filas((String) c.get("clave_externa"))).isEqualTo(1);
  }

  @Test
  void elAsistenteTambienPuedeCrearYQuedaAuditado() throws Exception {
    Map<String, Object> c = turno("11:00:00");
    long id = api.leer(api.post(asistente, c).andExpect(status().isCreated())).get("id").asLong();
    Map<String, Object> fila =
        jdbc.queryForMap(
            "SELECT usuario_id, recurso, detalle::text AS detalle FROM auditoria_log"
                + " WHERE accion = 'TURNO_ALTA' AND recurso_id = ?",
            id);
    assertThat(fila.get("usuario_id")).isEqualTo(asistente.usuarioId());
    assertThat(fila.get("recurso")).isEqualTo("turno");
    assertThat((String) fila.get("detalle")).contains("profesional_id");
  }

  @Test
  void sinSesionEs401() throws Exception {
    mvc.perform(
            org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/turnos")
                .with(
                    org.springframework.security.test.web.servlet.request
                        .SecurityMockMvcRequestPostProcessors.csrf()
                        .asHeader())
                .contentType("application/json")
                .content("{}"))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void sinClaveExternaEs400YNoCreaNada() throws Exception {
    Map<String, Object> c = turno("10:00:00");
    c.remove("clave_externa");
    api.post(admin, c)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.codigo").value("CLAVE_EXTERNA_REQUERIDA"));
    assertThat(
            jdbc.queryForObject(
                "SELECT count(*) FROM turno WHERE profesional_id = ?", Long.class, prof))
        .isZero();
  }

  @Test
  void camposObligatoriosOFechaMalFormadaEs400() throws Exception {
    Map<String, Object> c = turno("10:00:00");
    c.remove("paciente_id");
    c.put("fecha_hora_inicio", "mañana");
    api.post(admin, c)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.codigo").value("DATOS_INVALIDOS"))
        .andExpect(jsonPath("$.campos[0]").value("paciente_id"))
        .andExpect(jsonPath("$.campos[1]").value("fecha_hora_inicio"));
  }

  @Test
  void referenciasInexistentesEs404() throws Exception {
    Map<String, Object> a = turno("10:00:00");
    a.put("paciente_id", -1);
    api.post(admin, a)
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.codigo").value("PACIENTE_NO_ENCONTRADO"));
    Map<String, Object> b = turno("10:00:00");
    b.put("prestacion_id", -1);
    api.post(admin, b)
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.codigo").value("PRESTACION_NO_ENCONTRADA"));
    Map<String, Object> d = turno("10:00:00");
    d.put("profesional_id", -1);
    api.post(admin, d)
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.codigo").value("PROFESIONAL_NO_ENCONTRADO"));
  }

  @Test
  void prestacionInactivaEs409() throws Exception {
    long inactiva = TurnosApi.prestacion(jdbc, 30, false);
    Map<String, Object> c = TurnosApi.cuerpo(pac, prof, inactiva, TurnosApi.lunes("10:00:00"));
    api.post(admin, c)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.codigo").value("PRESTACION_INACTIVA"));
    assertThat(filas((String) c.get("clave_externa"))).isZero();
  }

  @Test
  void reintentoConLaMismaClaveDevuelve200DuplicadoSinFilaNueva() throws Exception {
    Map<String, Object> c = turno("10:00:00");
    long id = api.leer(api.post(admin, c).andExpect(status().isCreated())).get("id").asLong();
    api.post(admin, c)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(id))
        .andExpect(jsonPath("$.duplicado").value(true));
    assertThat(filas((String) c.get("clave_externa"))).isEqualTo(1);
  }

  @Test
  void reintentoDevuelveElTurnoAunqueElCupoYaFueTomadoDespues() throws Exception {
    Map<String, Object> c = turno("10:00:00");
    long id = api.leer(api.post(admin, c).andExpect(status().isCreated())).get("id").asLong();
    // el original se cancela y otro paciente toma el cupo
    jdbc.update("UPDATE turno SET estado = 'CANCELADO' WHERE id = ?", id);
    api.post(admin, turno("10:00:00")).andExpect(status().isCreated());
    api.post(admin, c)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(id))
        .andExpect(jsonPath("$.duplicado").value(true));
  }

  @Test
  void solapamientoParcialEs409ConElTurnoEnConflicto() throws Exception {
    long id =
        api.leer(api.post(admin, turno("10:00:00")).andExpect(status().isCreated()))
            .get("id")
            .asLong();
    Map<String, Object> c = turno("10:15:00");
    api.post(admin, c)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.codigo").value("TURNO_SOLAPADO"))
        .andExpect(jsonPath("$.conflicto.id").value(id))
        .andExpect(jsonPath("$.conflicto.fecha_hora_fin").value("2026-12-14T10:30:00-03:00"));
    assertThat(filas((String) c.get("clave_externa"))).isZero();
  }

  @Test
  void solapamientoContenidoYEnvolventeSon409() throws Exception {
    long pres60 = TurnosApi.prestacion(jdbc, 60, true);
    api.post(admin, TurnosApi.cuerpo(pac, prof, pres60, TurnosApi.lunes("14:00:00")))
        .andExpect(status().isCreated());
    api.post(admin, turno("14:15:00"))
        .andExpect(status().isConflict()); // contenido en el existente
    api.post(admin, TurnosApi.cuerpo(pac, prof, pres60, TurnosApi.lunes("13:30:00")))
        .andExpect(status().isConflict()); // pisa el inicio
  }

  @Test
  void turnosContiguosSeAceptan() throws Exception {
    api.post(admin, turno("10:00:00")).andExpect(status().isCreated());
    api.post(admin, turno("10:30:00")).andExpect(status().isCreated());
    api.post(admin, turno("09:30:00")).andExpect(status().isCreated());
  }

  @Test
  void otroProfesionalNoColisiona() throws Exception {
    Sesion otro = SesionTestSupport.sesion(jdbc, Rol.ADMIN);
    long prof2 = TurnosApi.profesional(jdbc, otro);
    api.post(admin, turno("10:00:00")).andExpect(status().isCreated());
    api.post(admin, TurnosApi.cuerpo(pac, prof2, pres30, TurnosApi.lunes("10:00:00")))
        .andExpect(status().isCreated());
  }

  @Test
  void cupoCanceladoSePuedeReagendar() throws Exception {
    long id =
        api.leer(api.post(admin, turno("10:00:00")).andExpect(status().isCreated()))
            .get("id")
            .asLong();
    jdbc.update("UPDATE turno SET estado = 'CANCELADO' WHERE id = ?", id);
    api.post(admin, turno("10:00:00")).andExpect(status().isCreated());
  }

  @Test
  void confirmadoTambienBloquea() throws Exception {
    long id =
        api.leer(api.post(admin, turno("10:00:00")).andExpect(status().isCreated()))
            .get("id")
            .asLong();
    jdbc.update("UPDATE turno SET estado = 'CONFIRMADO' WHERE id = ?", id);
    api.post(admin, turno("10:10:00")).andExpect(status().isConflict());
  }

  @Test
  void turnoConFinNuloDeFixtureViejoOcupaDesdeSuInicio() throws Exception {
    jdbc.update(
        "INSERT INTO turno (paciente_id, profesional_id, prestacion_id, fecha_hora_inicio,"
            + " estado, origen) VALUES (?, ?, ?, ?::timestamptz, 'RESERVADO', 'ADMIN')",
        pac,
        prof,
        pres30,
        "2026-12-14T10:00:00-03:00");
    api.post(admin, turno("10:00:00")).andExpect(status().isConflict());
  }

  @Test
  void fueraDelHorarioEs409() throws Exception {
    api.post(admin, turno("08:30:00"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.codigo").value("FUERA_DE_HORARIO"));
    api.post(admin, turno("17:45:00")) // termina 18:15, excede el cierre
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.codigo").value("FUERA_DE_HORARIO"));
    // martes: sin horario configurado
    Map<String, Object> martes = turno("10:00:00");
    martes.put("fecha_hora_inicio", "2026-12-15T10:00:00-03:00");
    api.post(admin, martes)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.codigo").value("FUERA_DE_HORARIO"));
    // justo en los límites: entra
    api.post(admin, turno("09:00:00")).andExpect(status().isCreated());
    api.post(admin, turno("17:30:00")).andExpect(status().isCreated());
  }

  @Test
  void elHorarioSeEvaluaEnLaZonaDelConsultorioNoEnUtc() throws Exception {
    // 12:00Z = 09:00 en Buenos Aires: entra; 11:00Z = 08:00 BA: fuera
    Map<String, Object> dentro = turno("10:00:00");
    dentro.put("fecha_hora_inicio", "2026-12-14T12:00:00Z");
    api.post(admin, dentro).andExpect(status().isCreated());
    Map<String, Object> fuera = turno("10:00:00");
    fuera.put("fecha_hora_inicio", "2026-12-14T11:00:00Z");
    api.post(admin, fuera).andExpect(status().isConflict());
  }

  @Test
  void dentroDeUnBloqueoEs409() throws Exception {
    jdbc.update(
        "INSERT INTO bloqueo_agenda (profesional_id, fecha, hora_inicio, hora_fin, motivo)"
            + " VALUES (?, DATE '2026-12-14', TIME '13:00', TIME '14:00', 'almuerzo')",
        prof);
    api.post(admin, turno("13:15:00"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.codigo").value("TURNO_EN_BLOQUEO"));
    api.post(admin, turno("12:45:00")) // 12:45-13:15 pisa el bloqueo
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.codigo").value("TURNO_EN_BLOQUEO"));
    api.post(admin, turno("14:00:00")).andExpect(status().isCreated());
    api.post(admin, turno("12:30:00")).andExpect(status().isCreated());
  }
}
