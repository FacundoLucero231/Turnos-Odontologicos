package com.globalodontologia.api;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.globalodontologia.api.SesionTestSupport.Sesion;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** Soporte de los tests de agenda/turnos (C-10): fixtures SQL propios y requests. */
final class TurnosApi {

  /** Lunes 2026-12-14 en la zona del consultorio. */
  static final String LUNES = "2026-12-14";

  private final MockMvc mvc;
  private final ObjectMapper json;

  TurnosApi(MockMvc mvc, ObjectMapper json) {
    this.mvc = mvc;
    this.json = json;
  }

  /** Profesional propio (usuario propio) con horario lunes 09:00-18:00. Devuelve su id. */
  static long profesional(JdbcTemplate jdbc, Sesion duenoUsuario) {
    long id =
        jdbc.queryForObject(
            "INSERT INTO profesional (usuario_id, especialidad, activo)"
                + " VALUES (?, 'Test', TRUE) RETURNING id",
            Long.class,
            duenoUsuario.usuarioId());
    jdbc.update(
        "INSERT INTO horario_profesional (profesional_id, dia_semana, hora_inicio, hora_fin)"
            + " VALUES (?, 1, TIME '09:00', TIME '18:00')",
        id);
    return id;
  }

  static long prestacion(JdbcTemplate jdbc, int duracionMin, boolean activa) {
    return jdbc.queryForObject(
        "INSERT INTO prestacion (nombre, duracion_min, activa) VALUES (?, ?, ?) RETURNING id",
        Long.class,
        "Prestacion " + UUID.randomUUID(),
        duracionMin,
        activa);
  }

  static long paciente(JdbcTemplate jdbc) {
    return jdbc.queryForObject(
        "INSERT INTO paciente (nombre, apellido) VALUES ('Ana', ?) RETURNING id",
        Long.class,
        "zz" + UUID.randomUUID().toString().substring(0, 8));
  }

  static Map<String, Object> cuerpo(long paciente, long profesional, long prestacion, String ini) {
    Map<String, Object> c = new LinkedHashMap<>();
    c.put("clave_externa", "t-" + UUID.randomUUID());
    c.put("paciente_id", paciente);
    c.put("profesional_id", profesional);
    c.put("prestacion_id", prestacion);
    c.put("fecha_hora_inicio", ini);
    return c;
  }

  /** ISO con offset del consultorio para un horario del lunes de prueba. */
  static String lunes(String hora) {
    return LUNES + "T" + hora + "-03:00";
  }

  ResultActions post(Sesion s, Map<String, Object> cuerpo) throws Exception {
    return mvc.perform(
        MockMvcRequestBuilders.post("/api/turnos")
            .session(s.http())
            .with(csrf().asHeader())
            .contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(cuerpo)));
  }

  ResultActions get(Sesion s, String url) throws Exception {
    return mvc.perform(MockMvcRequestBuilders.get(url).session(s.http()));
  }

  ResultActions getSinSesion(String url) throws Exception {
    return mvc.perform(MockMvcRequestBuilders.get(url));
  }

  JsonNode leer(ResultActions r) throws Exception {
    return json.readTree(r.andReturn().getResponse().getContentAsString());
  }

  ResultActions patchEstado(Sesion s, long id, String estado) throws Exception {
    Map<String, Object> cuerpo = new LinkedHashMap<>();
    cuerpo.put("estado", estado);
    return mvc.perform(
        MockMvcRequestBuilders.patch("/api/turnos/" + id + "/estado")
            .session(s.http())
            .with(csrf().asHeader())
            .contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(cuerpo)));
  }

  ResultActions reprogramar(Sesion s, long id, Map<String, Object> cuerpo) throws Exception {
    return mvc.perform(
        MockMvcRequestBuilders.post("/api/turnos/" + id + "/reprogramar")
            .session(s.http())
            .with(csrf().asHeader())
            .contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(cuerpo)));
  }

  ResultActions postBloqueo(Sesion s, Map<String, Object> cuerpo) throws Exception {
    return mvc.perform(
        MockMvcRequestBuilders.post("/api/bloqueos")
            .session(s.http())
            .with(csrf().asHeader())
            .contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(cuerpo)));
  }

  static Map<String, Object> bloqueo(
      long profesional, String fecha, String desde, String hasta, String motivo) {
    Map<String, Object> c = new LinkedHashMap<>();
    c.put("profesional_id", profesional);
    c.put("fecha", fecha);
    c.put("hora_inicio", desde);
    c.put("hora_fin", hasta);
    c.put("motivo", motivo);
    return c;
  }

  /** Alta por API (como ADMIN) y devuelve el id; falla si no responde 201. */
  long crear(Sesion s, long paciente, long profesional, long prestacion, String hora)
      throws Exception {
    return leer(post(s, cuerpo(paciente, profesional, prestacion, lunes(hora)))
            .andExpect(
                org.springframework.test.web.servlet.result.MockMvcResultMatchers.status()
                    .isCreated()))
        .get("id")
        .asLong();
  }
}
