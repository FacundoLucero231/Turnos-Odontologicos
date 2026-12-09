package com.globalodontologia.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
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

/** Tareas 10.1 y 10.3: baja lógica y reactivación (design D8/D13). */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class PacienteBajaYReactivacionApiIntegrationTest {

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

  @Test
  void bajaDeAdminDejaInactivoConFechaYSinTocarTurnos() throws Exception {
    long id = api.crear(admin, PacientesApi.nuevo());
    long profesional = crearProfesional();
    long prestacion =
        jdbc.queryForObject(
            "INSERT INTO prestacion (nombre, duracion_min) VALUES (?, 30) RETURNING id",
            Long.class,
            "P-" + id);
    jdbc.update(
        "INSERT INTO turno (paciente_id, profesional_id, prestacion_id, fecha_hora_inicio,"
            + " fecha_hora_fin, estado, origen, clave_externa) VALUES (?, ?, ?, now() + interval '1 day',"
            + " now() + interval '1 day 30 minutes', 'RESERVADO', 'ADMIN', ?)",
        id,
        profesional,
        prestacion,
        "t-" + id);

    api.delete(admin, id).andExpect(status().isNoContent());

    Map<String, Object> fila =
        jdbc.queryForMap("SELECT activo, dado_de_baja_en FROM paciente WHERE id = ?", id);
    assertThat(fila.get("activo")).isEqualTo(false);
    assertThat(fila.get("dado_de_baja_en")).isNotNull();
    assertThat(
            jdbc.queryForObject("SELECT count(*) FROM turno WHERE paciente_id = ?", Long.class, id))
        .isEqualTo(1);
    assertThat(eventos("PACIENTE_BAJA", id)).isEqualTo(1);
    assertThat(
            jdbc.queryForObject(
                "SELECT detalle->'activo'->>'antes' FROM auditoria_log WHERE accion ="
                    + " 'PACIENTE_BAJA' AND recurso_id = ?",
                String.class,
                id))
        .isEqualTo("true");
  }

  private long crearProfesional() {
    Long usuario = admin.usuarioId();
    return jdbc.queryForObject(
        "INSERT INTO profesional (usuario_id, matricula) VALUES (?, ?) RETURNING id",
        Long.class,
        usuario,
        "M-" + usuario);
  }

  @Test
  void bajaRepetidaEs204SinSegundoEventoYInexistenteEs404() throws Exception {
    long id = api.crear(admin, PacientesApi.nuevo());
    api.delete(admin, id).andExpect(status().isNoContent());
    api.delete(admin, id).andExpect(status().isNoContent());
    assertThat(eventos("PACIENTE_BAJA", id)).isEqualTo(1);
    assertThat(jdbc.queryForObject("SELECT count(*) FROM paciente WHERE id = ?", Long.class, id))
        .isEqualTo(1);
    api.delete(admin, 987654321L)
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.codigo").value("PACIENTE_NO_ENCONTRADO"));
  }

  @Test
  void asistenteNoPuedeDarDeBaja() throws Exception {
    long id = api.crear(admin, PacientesApi.nuevo());
    api.delete(asistente, id).andExpect(status().isForbidden());
    assertThat(jdbc.queryForObject("SELECT activo FROM paciente WHERE id = ?", Boolean.class, id))
        .isTrue();
  }

  @Test
  void reactivacionPorAdminVuelveActivoYAuditaConSuUsuario() throws Exception {
    String s = PacientesApi.apellidoUnico();
    Map<String, Object> cuerpo = PacientesApi.nuevo();
    cuerpo.put("apellido", s);
    long id = api.crear(admin, cuerpo);
    api.delete(admin, id).andExpect(status().isNoContent());

    api.reactivar(admin, id)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(id))
        .andExpect(jsonPath("$.activo").value(true))
        .andExpect(jsonPath("$.dado_de_baja_en").doesNotExist());
    assertThat(
            jdbc.queryForObject(
                "SELECT dado_de_baja_en IS NULL FROM paciente WHERE id = ?", Boolean.class, id))
        .isTrue();
    assertThat(api.leer(api.get(admin, "/api/pacientes?buscar=" + s)).get("total").asInt())
        .isEqualTo(1);
    Map<String, Object> fila =
        jdbc.queryForMap(
            "SELECT usuario_id, detalle->'activo'->>'antes' AS antes,"
                + " detalle->'activo'->>'despues' AS despues FROM auditoria_log"
                + " WHERE accion = 'PACIENTE_REACTIVA' AND recurso_id = ?",
            id);
    assertThat(fila.get("usuario_id")).isEqualTo(admin.usuarioId());
    assertThat(fila.get("antes")).isEqualTo("false");
    assertThat(fila.get("despues")).isEqualTo("true");
  }

  @Test
  void reactivarUnoActivoEs200SinEventoEInexistenteEs404() throws Exception {
    long id = api.crear(admin, PacientesApi.nuevo());
    api.reactivar(admin, id).andExpect(status().isOk()).andExpect(jsonPath("$.activo").value(true));
    assertThat(eventos("PACIENTE_REACTIVA", id)).isZero();
    api.reactivar(admin, 987654321L)
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.codigo").value("PACIENTE_NO_ENCONTRADO"));
  }

  @Test
  void asistenteNoPuedeReactivarYQuedaAuditado() throws Exception {
    long id = api.crear(admin, PacientesApi.nuevo());
    api.delete(admin, id).andExpect(status().isNoContent());
    api.reactivar(asistente, id)
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.codigo").value("ACCESO_DENEGADO"));
    assertThat(jdbc.queryForObject("SELECT activo FROM paciente WHERE id = ?", Boolean.class, id))
        .isFalse();
    assertThat(
            jdbc.queryForObject(
                "SELECT count(*) FROM auditoria_log WHERE accion = 'ACCESO_DENEGADO'"
                    + " AND usuario_id = ?",
                Long.class,
                asistente.usuarioId()))
        .isEqualTo(1);
  }

  @Test
  void flujoCompletoAltaConDniDeInactivoReactivarSinDuplicados() throws Exception {
    String dni = PacientesApi.dniAleatorio();
    Map<String, Object> original = PacientesApi.nuevo();
    original.put("dni", dni);
    long id = api.crear(admin, original);
    api.delete(admin, id).andExpect(status().isNoContent());

    Map<String, Object> nuevo = PacientesApi.nuevo();
    nuevo.put("dni", dni);
    JsonNode conflicto = api.leer(api.post(admin, nuevo).andExpect(status().isConflict()));
    assertThat(conflicto.get("paciente_activo").asBoolean()).isFalse();
    long idExistente = conflicto.get("paciente_id").asLong();
    assertThat(idExistente).isEqualTo(id);

    api.reactivar(admin, idExistente).andExpect(status().isOk());
    assertThat(
            jdbc.queryForObject(
                "SELECT count(*) FROM paciente WHERE dni_hash = (SELECT dni_hash"
                    + " FROM paciente WHERE id = ?)",
                Long.class,
                id))
        .isEqualTo(1);
  }
}
