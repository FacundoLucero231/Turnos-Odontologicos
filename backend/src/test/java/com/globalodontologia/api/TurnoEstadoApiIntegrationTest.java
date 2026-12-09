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

/** C-10 tasks 5.2/5.3: PATCH /api/turnos/{id}/estado y su auditoría (design D6). */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class TurnoEstadoApiIntegrationTest {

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

  private int hora = 9;

  /** Turno nuevo (horas distintas dentro del horario) llevado al estado de partida. */
  private long turnoEn(String estado) throws Exception {
    long id = api.crear(admin, pac, prof, pres30, String.format("%02d:00:00", hora++));
    jdbc.update("UPDATE turno SET estado = ?::estado_turno WHERE id = ?", estado, id);
    return id;
  }

  private String estado(long id) {
    return jdbc.queryForObject("SELECT estado::text FROM turno WHERE id = ?", String.class, id);
  }

  private List<Map<String, Object>> auditoria(long id) {
    return jdbc.queryForList(
        "SELECT usuario_id, recurso, detalle::text AS detalle FROM auditoria_log"
            + " WHERE accion = 'TURNO_ESTADO' AND recurso_id = ? ORDER BY id",
        id);
  }

  private void transicion(String desde, String hacia) throws Exception {
    long id = turnoEn(desde);
    api.patchEstado(asistente, id, hacia)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.estado").value(hacia))
        .andExpect(jsonPath("$.id").value(id));
    assertThat(estado(id)).isEqualTo(hacia);
    List<Map<String, Object>> filas = auditoria(id);
    assertThat(filas).hasSize(1);
    assertThat(filas.get(0).get("recurso")).isEqualTo("turno");
    assertThat(filas.get(0).get("usuario_id")).isEqualTo(asistente.usuarioId());
    assertThat((String) filas.get(0).get("detalle"))
        .contains("\"antes\": \"" + desde + "\"")
        .contains("\"despues\": \"" + hacia + "\"");
  }

  @Test
  void cadaAristaValidaDeReservadoRespondeYAudita() throws Exception {
    transicion("RESERVADO", "CONFIRMADO");
    transicion("RESERVADO", "CANCELADO");
    transicion("RESERVADO", "AUSENTE");
  }

  @Test
  void cadaAristaValidaDeConfirmadoYAusenteRespondeYAudita() throws Exception {
    transicion("CONFIRMADO", "ATENDIDO");
    transicion("CONFIRMADO", "CANCELADO");
    transicion("CONFIRMADO", "AUSENTE");
    transicion("CONFIRMADO", "RESERVADO");
    transicion("AUSENTE", "RESERVADO");
  }

  @Test
  void desdeTerminalEs409SinModificarNiAuditar() throws Exception {
    for (String terminal : List.of("ATENDIDO", "CANCELADO")) {
      long id = turnoEn(terminal);
      api.patchEstado(admin, id, "RESERVADO")
          .andExpect(status().isConflict())
          .andExpect(jsonPath("$.codigo").value("TRANSICION_INVALIDA"));
      assertThat(estado(id)).isEqualTo(terminal);
      assertThat(auditoria(id)).isEmpty();
    }
  }

  @Test
  void saltoDirectoReservadoAAtendidoEs409() throws Exception {
    long id = turnoEn("RESERVADO");
    api.patchEstado(admin, id, "ATENDIDO")
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.codigo").value("TRANSICION_INVALIDA"));
    assertThat(estado(id)).isEqualTo("RESERVADO");
    assertThat(auditoria(id)).isEmpty();
  }

  @Test
  void reprogramadoOEstadoInvalidoOAusenteEs400() throws Exception {
    long id = turnoEn("RESERVADO");
    api.patchEstado(admin, id, "REPROGRAMADO")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.codigo").value("DATOS_INVALIDOS"))
        .andExpect(jsonPath("$.campos[0]").value("estado"));
    api.patchEstado(admin, id, "PAGADO").andExpect(status().isBadRequest());
    api.patchEstado(admin, id, "confirmado").andExpect(status().isBadRequest());
    Map<String, Object> sinEstado = new LinkedHashMap<>();
    org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder req =
        org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch(
                "/api/turnos/" + id + "/estado")
            .session(admin.http())
            .with(
                org.springframework.security.test.web.servlet.request
                    .SecurityMockMvcRequestPostProcessors.csrf()
                    .asHeader())
            .contentType("application/json")
            .content(om.writeValueAsString(sinEstado));
    mvc.perform(req).andExpect(status().isBadRequest());
    assertThat(estado(id)).isEqualTo("RESERVADO");
    assertThat(auditoria(id)).isEmpty();
  }

  @Test
  void idInexistenteEs404() throws Exception {
    api.patchEstado(admin, -1, "CONFIRMADO")
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.codigo").value("TURNO_NO_ENCONTRADO"));
  }

  @Test
  void reenviarElEstadoVigenteEs200SinSegundaFilaDeAuditoria() throws Exception {
    long id = turnoEn("RESERVADO");
    api.patchEstado(admin, id, "CONFIRMADO").andExpect(status().isOk());
    api.patchEstado(admin, id, "CONFIRMADO")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.estado").value("CONFIRMADO"));
    assertThat(auditoria(id)).hasSize(1);
  }

  @Test
  void sinSesionEs401() throws Exception {
    mvc.perform(
            org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch(
                    "/api/turnos/1/estado")
                .with(
                    org.springframework.security.test.web.servlet.request
                        .SecurityMockMvcRequestPostProcessors.csrf()
                        .asHeader())
                .contentType("application/json")
                .content("{\"estado\":\"CONFIRMADO\"}"))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void desconfirmarYRecuperarAusenteReabrenElCupoSoloSiNoHayConflicto() throws Exception {
    // un AUSENTE libera el cupo: otro turno puede tomarlo; recuperarlo a RESERVADO entonces
    // colisionaría con el nuevo turno activo y debe rechazarse (RN-01 sigue siendo absoluta)
    long ausente = turnoEn("AUSENTE");
    String horaAusente =
        jdbc.queryForObject(
            "SELECT to_char(fecha_hora_inicio AT TIME ZONE 'America/Argentina/Buenos_Aires',"
                + " 'HH24:MI:SS') FROM turno WHERE id = ?",
            String.class,
            ausente);
    api.crear(admin, pac, prof, pres30, horaAusente);
    api.patchEstado(admin, ausente, "RESERVADO")
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.codigo").value("TURNO_SOLAPADO"));
    assertThat(estado(ausente)).isEqualTo("AUSENTE");
    assertThat(auditoria(ausente)).isEmpty();
  }
}
