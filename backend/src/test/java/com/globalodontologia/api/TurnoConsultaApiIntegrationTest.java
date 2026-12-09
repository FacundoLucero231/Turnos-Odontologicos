package com.globalodontologia.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.globalodontologia.api.SesionTestSupport.Sesion;
import com.globalodontologia.domain.Rol;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** C-10 tramo mínimo (tasks 7.1, 7.3, 7.4): agenda del día, disponibilidad y catálogos. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class TurnoConsultaApiIntegrationTest {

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

  private void crear(String hora) throws Exception {
    api.post(admin, TurnosApi.cuerpo(pac, prof, pres30, TurnosApi.lunes(hora)))
        .andExpect(status().isCreated());
  }

  private String agenda(String fecha) {
    return "/api/turnos?fecha=" + fecha + "&profesional_id=" + prof;
  }

  private String disp(String extra) {
    return "/api/turnos/disponibilidad?fecha="
        + TurnosApi.LUNES
        + "&profesional_id="
        + prof
        + extra;
  }

  @Test
  void agendaDelDiaListaSoloEseDiaOrdenadaYEnriquecida() throws Exception {
    crear("11:00:00");
    crear("10:00:00");
    api.post(
            admin,
            TurnosApi.cuerpo(pac, prof, pres30, "2026-12-15T10:00:00-03:00")) // martes: fuera
        .andExpect(status().isConflict());
    api.get(asistente, agenda(TurnosApi.LUNES))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(2))
        .andExpect(jsonPath("$[0].fecha_hora_inicio").value("2026-12-14T10:00:00-03:00"))
        .andExpect(jsonPath("$[1].fecha_hora_inicio").value("2026-12-14T11:00:00-03:00"))
        .andExpect(jsonPath("$[0].paciente.nombre").value("Ana"))
        .andExpect(jsonPath("$[0].prestacion.nombre").isNotEmpty())
        .andExpect(jsonPath("$[0].estado").value("RESERVADO"));
    api.get(asistente, agenda("2026-12-15")).andExpect(jsonPath("$.length()").value(0));
  }

  @Test
  void filtraPorProfesionalYElDiaSeCortaEnLaZonaDelConsultorio() throws Exception {
    crear("10:00:00");
    Sesion otro = SesionTestSupport.sesion(jdbc, Rol.ADMIN);
    long prof2 = TurnosApi.profesional(jdbc, otro);
    api.get(admin, "/api/turnos?fecha=" + TurnosApi.LUNES + "&profesional_id=" + prof2)
        .andExpect(jsonPath("$.length()").value(0));
    // 02:00Z del martes sigue siendo lunes 23:00 en BA, y 03:00Z del lunes es domingo 00:00 BA
    jdbc.update(
        "INSERT INTO turno (paciente_id, profesional_id, prestacion_id, fecha_hora_inicio,"
            + " fecha_hora_fin, estado, origen) VALUES (?, ?, ?, '2026-12-15T02:00:00Z',"
            + " '2026-12-15T02:30:00Z', 'RESERVADO', 'ADMIN')",
        pac,
        prof,
        pres30);
    api.get(admin, agenda(TurnosApi.LUNES)).andExpect(jsonPath("$.length()").value(2));
  }

  @Test
  void agendaExigeFechaYValidaVista() throws Exception {
    api.get(admin, "/api/turnos").andExpect(status().isBadRequest());
    api.get(admin, "/api/turnos?fecha=xx").andExpect(status().isBadRequest());
    api.get(admin, agenda(TurnosApi.LUNES) + "&vista=mensual").andExpect(status().isBadRequest());
  }

  @Test
  void vistaSemanalDevuelveSieteDias() throws Exception {
    crear("10:00:00");
    api.get(admin, agenda("2026-12-10") + "&vista=semanal")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(1));
    api.get(admin, agenda("2026-12-15") + "&vista=semanal")
        .andExpect(jsonPath("$.length()").value(0));
  }

  @Test
  void sinSesionAgendaEs401() throws Exception {
    api.getSinSesion(agenda(TurnosApi.LUNES)).andExpect(status().isUnauthorized());
  }

  @Test
  void disponibilidadSinTurnosDevuelveElHorarioCompleto() throws Exception {
    api.get(asistente, disp(""))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.huecos.length()").value(1))
        .andExpect(jsonPath("$.huecos[0].inicio").value("2026-12-14T09:00:00-03:00"))
        .andExpect(jsonPath("$.huecos[0].fin").value("2026-12-14T18:00:00-03:00"));
  }

  @Test
  void disponibilidadExcluyeTurnosYBloqueos() throws Exception {
    crear("10:00:00");
    jdbc.update(
        "INSERT INTO bloqueo_agenda (profesional_id, fecha, hora_inicio, hora_fin)"
            + " VALUES (?, DATE '2026-12-14', TIME '13:00', TIME '14:00')",
        prof);
    JsonNode r = api.leer(api.get(admin, disp("")).andExpect(status().isOk()));
    assertThat(r.get("huecos")).hasSize(3);
    assertThat(r.at("/huecos/0/fin").asText()).isEqualTo("2026-12-14T10:00:00-03:00");
    assertThat(r.at("/huecos/1/inicio").asText()).isEqualTo("2026-12-14T10:30:00-03:00");
    assertThat(r.at("/huecos/1/fin").asText()).isEqualTo("2026-12-14T13:00:00-03:00");
    assertThat(r.at("/huecos/2/inicio").asText()).isEqualTo("2026-12-14T14:00:00-03:00");
  }

  @Test
  void disponibilidadIgnoraTurnosCancelados() throws Exception {
    crear("10:00:00");
    jdbc.update("UPDATE turno SET estado = 'CANCELADO' WHERE profesional_id = ?", prof);
    api.get(admin, disp("")).andExpect(jsonPath("$.huecos.length()").value(1));
  }

  @Test
  void conPrestacionDivideEnSlotsDeSuDuracion() throws Exception {
    long pres60 = TurnosApi.prestacion(jdbc, 60, true);
    JsonNode r =
        api.leer(api.get(admin, disp("&prestacion_id=" + pres60)).andExpect(status().isOk()));
    assertThat(r.get("duracion_min").asInt()).isEqualTo(60);
    assertThat(r.get("huecos")).hasSize(9);
    assertThat(r.at("/huecos/8/fin").asText()).isEqualTo("2026-12-14T18:00:00-03:00");
    JsonNode r30 =
        api.leer(api.get(admin, disp("&prestacion_id=" + pres30)).andExpect(status().isOk()));
    assertThat(r30.get("huecos")).hasSize(18);
  }

  @Test
  void disponibilidadValidaParametrosYProfesional() throws Exception {
    api.get(admin, "/api/turnos/disponibilidad?profesional_id=" + prof)
        .andExpect(status().isBadRequest());
    api.get(admin, "/api/turnos/disponibilidad?fecha=" + TurnosApi.LUNES)
        .andExpect(status().isBadRequest());
    api.get(admin, "/api/turnos/disponibilidad?fecha=" + TurnosApi.LUNES + "&profesional_id=-1")
        .andExpect(status().isNotFound());
    api.get(admin, disp("&prestacion_id=-1")).andExpect(status().isNotFound());
  }

  @Test
  void diaSinHorarioNoTieneHuecos() throws Exception {
    api.get(admin, "/api/turnos/disponibilidad?fecha=2026-12-15&profesional_id=" + prof)
        .andExpect(jsonPath("$.huecos.length()").value(0));
  }

  @Test
  void horarioConVigenciaVencidaNoCuenta() throws Exception {
    jdbc.update(
        "UPDATE horario_profesional SET vigente_hasta = DATE '2026-12-13' WHERE profesional_id = ?",
        prof);
    api.get(admin, disp("")).andExpect(jsonPath("$.huecos.length()").value(0));
  }

  @Test
  void catalogoDePrestacionesActivasEsLegibleParaAsistente() throws Exception {
    long inactiva = TurnosApi.prestacion(jdbc, 20, false);
    JsonNode r =
        api.leer(api.get(asistente, "/api/turnos/prestaciones").andExpect(status().isOk()));
    boolean tieneActiva = false;
    for (JsonNode p : r) {
      assertThat(p.get("id").asLong()).isNotEqualTo(inactiva);
      tieneActiva |= p.get("id").asLong() == pres30;
      assertThat(p.has("duracion_min")).isTrue();
    }
    assertThat(tieneActiva).isTrue();
    api.getSinSesion("/api/turnos/prestaciones").andExpect(status().isUnauthorized());
  }

  @Test
  void listaDeProfesionalesActivosConNombre() throws Exception {
    JsonNode r =
        api.leer(api.get(asistente, "/api/turnos/profesionales").andExpect(status().isOk()));
    boolean encontrado = false;
    for (JsonNode p : r) {
      if (p.get("id").asLong() == prof) {
        encontrado = true;
        assertThat(p.get("nombre").asText()).isEqualTo("Usuario de prueba");
      }
    }
    assertThat(encontrado).isTrue();
    jdbc.update("UPDATE profesional SET activo = FALSE WHERE id = ?", prof);
    for (JsonNode p : api.leer(api.get(admin, "/api/turnos/profesionales"))) {
      assertThat(p.get("id").asLong()).isNotEqualTo(prof);
    }
  }
}
