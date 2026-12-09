package com.globalodontologia.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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

/** Tarea 7.1: alta de paciente (spec pacientes «Alta», «DNI normalizado y único», validación). */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class PacienteAltaApiIntegrationTest {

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

  private long eventos(String accion, long pacienteId) {
    return jdbc.queryForObject(
        "SELECT count(*) FROM auditoria_log WHERE accion = ? AND recurso = 'paciente'"
            + " AND recurso_id = ?",
        Long.class,
        accion,
        pacienteId);
  }

  @Test
  void altaValidaPorAdminYAsistenteDevuelve201() throws Exception {
    for (Sesion s : List.of(admin, asistente)) {
      String dni = PacientesApi.dniAleatorio();
      Map<String, Object> cuerpo = PacientesApi.nuevo();
      cuerpo.put("dni", dni);
      api.post(s, cuerpo)
          .andExpect(status().isCreated())
          .andExpect(jsonPath("$.id").isNumber())
          .andExpect(jsonPath("$.activo").value(true))
          .andExpect(jsonPath("$.duplicado").value(false))
          .andExpect(jsonPath("$.dni").value(dni))
          .andExpect(jsonPath("$.telefono").value("11 5555-1234"))
          .andExpect(jsonPath("$.creado_en").isNotEmpty());
    }
  }

  @Test
  void sinContactoEsDatosInvalidos() throws Exception {
    Map<String, Object> cuerpo = PacientesApi.nuevo();
    cuerpo.remove("telefono");
    api.post(admin, cuerpo)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.codigo").value("DATOS_INVALIDOS"))
        .andExpect(jsonPath("$.campos[0]").value("contacto"));
  }

  @Test
  void emailInvalidoYDniDeLongitudInvalida() throws Exception {
    Map<String, Object> mail = PacientesApi.nuevo();
    mail.put("email", "no-es-un-email");
    api.post(admin, mail)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.codigo").value("DATOS_INVALIDOS"))
        .andExpect(jsonPath("$.campos[0]").value("email"));

    Map<String, Object> dni = PacientesApi.nuevo();
    dni.put("dni", "123");
    api.post(admin, dni)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.codigo").value("DATOS_INVALIDOS"))
        .andExpect(jsonPath("$.campos[0]").value("dni"));
  }

  @Test
  void soloEmailComoContactoEsValido() throws Exception {
    Map<String, Object> cuerpo = PacientesApi.nuevo();
    cuerpo.remove("telefono");
    cuerpo.put("email", "ana@example.com");
    api.post(admin, cuerpo)
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.email").value("ana@example.com"));
  }

  @Test
  void dniConPuntosSeNormaliza() throws Exception {
    String dni = PacientesApi.dniAleatorio();
    Map<String, Object> cuerpo = PacientesApi.nuevo();
    cuerpo.put("dni", dni.substring(0, 2) + "." + dni.substring(2, 5) + "." + dni.substring(5));
    api.post(admin, cuerpo).andExpect(status().isCreated()).andExpect(jsonPath("$.dni").value(dni));
  }

  @Test
  void dniDuplicadoDeUnPacienteActivoEs409ConSuId() throws Exception {
    String dni = PacientesApi.dniAleatorio();
    Map<String, Object> primero = PacientesApi.nuevo();
    primero.put("dni", dni);
    long id = api.crear(admin, primero);

    Map<String, Object> segundo = PacientesApi.nuevo();
    segundo.put("dni", dni);
    api.post(admin, segundo)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.codigo").value("DNI_DUPLICADO"))
        .andExpect(jsonPath("$.paciente_id").value(id))
        .andExpect(jsonPath("$.paciente_activo").value(true));
    assertThat(
            jdbc.queryForObject(
                "SELECT count(*) FROM paciente WHERE clave_externa = ?",
                Long.class,
                segundo.get("clave_externa")))
        .isZero();
  }

  @Test
  void dniDeUnPacienteDeBajaInformaPacienteActivoFalse() throws Exception {
    String dni = PacientesApi.dniAleatorio();
    Map<String, Object> primero = PacientesApi.nuevo();
    primero.put("dni", dni);
    long id = api.crear(admin, primero);
    jdbc.update("UPDATE paciente SET activo = FALSE, dado_de_baja_en = now() WHERE id = ?", id);

    Map<String, Object> segundo = PacientesApi.nuevo();
    segundo.put("dni", dni);
    api.post(asistente, segundo)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.codigo").value("DNI_DUPLICADO"))
        .andExpect(jsonPath("$.paciente_id").value(id))
        .andExpect(jsonPath("$.paciente_activo").value(false));
  }

  @Test
  void auditaPacienteAltaConActorYSinDatosPersonalesYNoParaAltasRechazadas() throws Exception {
    String dni = PacientesApi.dniAleatorio();
    Map<String, Object> cuerpo = PacientesApi.nuevo();
    cuerpo.put("dni", dni);
    cuerpo.put("email", "reservado@example.com");
    long id = api.crear(asistente, cuerpo);

    Map<String, Object> fila =
        jdbc.queryForMap(
            "SELECT usuario_id, actor_tipo, detalle::text AS detalle FROM auditoria_log"
                + " WHERE accion = 'PACIENTE_ALTA' AND recurso = 'paciente' AND recurso_id = ?",
            id);
    assertThat(fila.get("usuario_id")).isEqualTo(asistente.usuarioId());
    assertThat(fila.get("actor_tipo")).isEqualTo("USUARIO");
    String detalle = (String) fila.get("detalle");
    assertThat(detalle).contains("dni", "email");
    assertThat(detalle)
        .doesNotContain(dni)
        .doesNotContain("reservado@example.com")
        .doesNotContain((String) cuerpo.get("apellido"));

    long antes =
        jdbc.queryForObject(
            "SELECT count(*) FROM auditoria_log WHERE accion = 'PACIENTE_ALTA'", Long.class);
    Map<String, Object> invalido = PacientesApi.nuevo();
    invalido.remove("telefono");
    api.post(admin, invalido).andExpect(status().isBadRequest());
    Map<String, Object> duplicado = PacientesApi.nuevo();
    duplicado.put("dni", dni);
    api.post(admin, duplicado).andExpect(status().isConflict());
    assertThat(
            jdbc.queryForObject(
                "SELECT count(*) FROM auditoria_log WHERE accion = 'PACIENTE_ALTA'", Long.class))
        .isEqualTo(antes);
    assertThat(eventos("PACIENTE_ALTA", id)).isEqualTo(1);
  }
}
