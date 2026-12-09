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

/** Tarea 7.3: alta idempotente por clave_externa (RN-13 / DD-07, design D11). */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class PacienteAltaIdempotenteIntegrationTest {

  @Autowired private MockMvc mvc;
  @Autowired private ObjectMapper om;
  @Autowired private JdbcTemplate jdbc;

  private PacientesApi api;
  private Sesion admin;

  @BeforeEach
  void preparar() {
    api = new PacientesApi(mvc, om);
    admin = SesionTestSupport.sesion(jdbc, Rol.ADMIN);
  }

  private long pacientes() {
    return jdbc.queryForObject("SELECT count(*) FROM paciente", Long.class);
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
  void sinClaveExternaEs400YNoCreaNada() throws Exception {
    long antes = pacientes();
    Map<String, Object> cuerpo = PacientesApi.nuevo();
    cuerpo.remove("clave_externa");
    api.post(admin, cuerpo)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.codigo").value("CLAVE_EXTERNA_REQUERIDA"));
    cuerpo.put("clave_externa", "   ");
    api.post(admin, cuerpo)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.codigo").value("CLAVE_EXTERNA_REQUERIDA"));
    assertThat(pacientes()).isEqualTo(antes);
  }

  @Test
  void reintentoConLaMismaClaveDevuelve200ConElMismoId() throws Exception {
    Map<String, Object> cuerpo = PacientesApi.nuevo();
    long id = api.crear(admin, cuerpo);
    api.post(admin, cuerpo)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(id))
        .andExpect(jsonPath("$.duplicado").value(true));
    assertThat(
            jdbc.queryForObject(
                "SELECT count(*) FROM paciente WHERE clave_externa = ?",
                Long.class,
                cuerpo.get("clave_externa")))
        .isEqualTo(1);
  }

  @Test
  void reintentoDeAltaConDniNoEs409() throws Exception {
    Map<String, Object> cuerpo = PacientesApi.nuevo();
    cuerpo.put("dni", PacientesApi.dniAleatorio());
    long id = api.crear(admin, cuerpo);
    api.post(admin, cuerpo)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(id))
        .andExpect(jsonPath("$.duplicado").value(true));
  }

  @Test
  void mismaClaveConBodyDistintoDevuelveElOriginalIntacto() throws Exception {
    Map<String, Object> cuerpo = PacientesApi.nuevo();
    long id = api.crear(admin, cuerpo);
    Map<String, Object> otro = PacientesApi.nuevo();
    otro.put("clave_externa", cuerpo.get("clave_externa"));
    otro.put("nombre", "Otro");
    api.post(admin, otro)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(id))
        .andExpect(jsonPath("$.nombre").value("Ana"));
    // Un body inválido tampoco se re-valida en el reintento
    otro.remove("telefono");
    api.post(admin, otro).andExpect(status().isOk()).andExpect(jsonPath("$.duplicado").value(true));
  }

  @Test
  void clavesDistintasConElMismoDniSon409() throws Exception {
    String dni = PacientesApi.dniAleatorio();
    Map<String, Object> a = PacientesApi.nuevo();
    a.put("dni", dni);
    api.crear(admin, a);
    Map<String, Object> b = PacientesApi.nuevo();
    b.put("dni", dni);
    api.post(admin, b)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.codigo").value("DNI_DUPLICADO"));
  }

  @Test
  void elReintentoNoDuplicaPacienteAltaYAuditaUnaLectura() throws Exception {
    Map<String, Object> cuerpo = PacientesApi.nuevo();
    long id = api.crear(admin, cuerpo);
    api.post(admin, cuerpo).andExpect(status().isOk());
    assertThat(eventos("PACIENTE_ALTA", id)).isEqualTo(1);
    assertThat(eventos("PACIENTE_LEE", id)).isEqualTo(1);
  }
}
