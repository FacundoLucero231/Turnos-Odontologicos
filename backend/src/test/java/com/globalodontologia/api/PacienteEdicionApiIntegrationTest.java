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

/** Tarea 9.3: rectificación de paciente (PUT). */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class PacienteEdicionApiIntegrationTest {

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
  void correccionDeTelefonoActualizaYMarcaActualizadoEn() throws Exception {
    Map<String, Object> cuerpo = PacientesApi.nuevo();
    long id = api.crear(admin, cuerpo);
    cuerpo.put("telefono", "11 9999-0000");
    JsonNode r =
        api.leer(
            api.put(asistente, id, cuerpo)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.telefono").value("11 9999-0000"))
                .andExpect(jsonPath("$.actualizado_en").isNotEmpty()));
    assertThat(r.get("actualizado_en").asText()).isNotBlank();
    Map<String, Object> fila =
        jdbc.queryForMap(
            "SELECT usuario_id, detalle->'campos' AS campos, detalle::text AS detalle"
                + " FROM auditoria_log WHERE accion = 'PACIENTE_EDITA' AND recurso_id = ?",
            id);
    assertThat(fila.get("usuario_id")).isEqualTo(asistente.usuarioId());
    assertThat(fila.get("campos").toString()).contains("telefono").doesNotContain("nombre");
    assertThat((String) fila.get("detalle")).doesNotContain("9999");
  }

  @Test
  void elDetalleDeAuditoriaTieneExactamenteLosCamposModificados() throws Exception {
    Map<String, Object> cuerpo = PacientesApi.nuevo();
    cuerpo.put("email", "a@b.co");
    long id = api.crear(admin, cuerpo);
    cuerpo.put("nombre", "Beatriz");
    cuerpo.put("email", "nuevo@b.co");
    api.put(admin, id, cuerpo).andExpect(status().isOk());
    List<String> campos =
        jdbc.queryForList(
            "SELECT jsonb_array_elements_text(detalle->'campos') FROM auditoria_log"
                + " WHERE accion = 'PACIENTE_EDITA' AND recurso_id = ?",
            String.class,
            id);
    assertThat(campos).containsExactlyInAnyOrder("nombre", "email");
  }

  @Test
  void conservarElPropioDniEs200() throws Exception {
    Map<String, Object> cuerpo = PacientesApi.nuevo();
    cuerpo.put("dni", PacientesApi.dniAleatorio());
    long id = api.crear(admin, cuerpo);
    api.put(admin, id, cuerpo).andExpect(status().isOk());
  }

  @Test
  void dniDeOtroPacienteEs409SinCambios() throws Exception {
    Map<String, Object> a = PacientesApi.nuevo();
    a.put("dni", PacientesApi.dniAleatorio());
    long idA = api.crear(admin, a);
    Map<String, Object> b = PacientesApi.nuevo();
    b.put("dni", PacientesApi.dniAleatorio());
    long idB = api.crear(admin, b);

    Map<String, Object> intento = new java.util.LinkedHashMap<>(a);
    intento.put("dni", b.get("dni"));
    intento.put("nombre", "Cambiado");
    api.put(admin, idA, intento)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.codigo").value("DNI_DUPLICADO"))
        .andExpect(jsonPath("$.paciente_id").value(idB))
        .andExpect(jsonPath("$.paciente_activo").value(true));
    api.get(admin, "/api/pacientes/" + idA)
        .andExpect(jsonPath("$.nombre").value("Ana"))
        .andExpect(jsonPath("$.dni").value(a.get("dni")));
  }

  @Test
  void inexistenteEs404YValidacionesDelAltaDan400() throws Exception {
    api.put(admin, 987654321L, PacientesApi.nuevo())
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.codigo").value("PACIENTE_NO_ENCONTRADO"));
    long id = api.crear(admin, PacientesApi.nuevo());
    Map<String, Object> invalido = PacientesApi.nuevo();
    invalido.remove("telefono");
    api.put(admin, id, invalido)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.codigo").value("DATOS_INVALIDOS"));
  }

  @Test
  void elPutIgnoraElCampoActivoParaAdminYAsistente() throws Exception {
    long id = api.crear(admin, PacientesApi.nuevo());
    api.delete(admin, id).andExpect(status().isNoContent());
    for (Sesion s : List.of(admin, asistente)) {
      Map<String, Object> cuerpo = PacientesApi.nuevo();
      cuerpo.put("activo", true);
      api.put(s, id, cuerpo)
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.activo").value(false));
    }
    assertThat(jdbc.queryForObject("SELECT activo FROM paciente WHERE id = ?", Boolean.class, id))
        .isFalse();
    assertThat(eventos("PACIENTE_REACTIVA", id)).isZero();
  }
}
