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

/** Tarea 9.1: lectura de detalle y búsqueda paginada (spec pacientes). */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class PacienteConsultaApiIntegrationTest {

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

  private long crear(String nombre, String apellido, String dni) throws Exception {
    Map<String, Object> cuerpo = PacientesApi.nuevo();
    cuerpo.put("nombre", nombre);
    cuerpo.put("apellido", apellido);
    if (dni != null) {
      cuerpo.put("dni", dni);
    }
    return api.crear(admin, cuerpo);
  }

  @Test
  void detalleDevuelveDatosEnClaroYAuditaLectura() throws Exception {
    Map<String, Object> cuerpo = PacientesApi.nuevo();
    cuerpo.put("dni", "30123456".equals("x") ? "" : PacientesApi.dniAleatorio());
    cuerpo.put("email", "ana@example.com");
    cuerpo.put("fecha_nacimiento", "1990-05-01");
    cuerpo.put("obra_social", "OSDE");
    cuerpo.put("nro_afiliado", "AF-9");
    long id = api.crear(asistente, cuerpo);

    api.get(admin, "/api/pacientes/" + id)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(id))
        .andExpect(jsonPath("$.dni").value(cuerpo.get("dni")))
        .andExpect(jsonPath("$.email").value("ana@example.com"))
        .andExpect(jsonPath("$.fecha_nacimiento").value("1990-05-01"))
        .andExpect(jsonPath("$.obra_social").value("OSDE"))
        .andExpect(jsonPath("$.nro_afiliado").value("AF-9"))
        .andExpect(jsonPath("$.consentimiento_datos").value(false))
        .andExpect(jsonPath("$.activo").value(true));
    assertThat(eventos("PACIENTE_LEE", id)).isEqualTo(1);
    assertThat(
            jdbc.queryForObject(
                "SELECT usuario_id FROM auditoria_log WHERE accion = 'PACIENTE_LEE'"
                    + " AND recurso_id = ?",
                Long.class,
                id))
        .isEqualTo(admin.usuarioId());
  }

  @Test
  void pacienteInexistenteEs404() throws Exception {
    api.get(admin, "/api/pacientes/987654321")
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.codigo").value("PACIENTE_NO_ENCONTRADO"));
    api.get(asistente, "/api/pacientes/987654322").andExpect(status().isNotFound());
  }

  @Test
  void busquedaPorPrefijoSinAcentosYPorDniConPuntos() throws Exception {
    String s = PacientesApi.apellidoUnico();
    String dni = PacientesApi.dniAleatorio();
    long perez = crear("Ana", s + "Pérez", dni);
    long peralta = crear("Luis", s + "Peralta", null);
    crear("Eva", s + "Gómez", null);

    JsonNode r =
        api.leer(api.get(admin, "/api/pacientes?buscar=" + s + "per").andExpect(status().isOk()));
    assertThat(r.get("total").asInt()).isEqualTo(2);
    assertThat(r.get("contenido").get(0).get("id").asLong()).isEqualTo(peralta);
    assertThat(r.get("contenido").get(1).get("id").asLong()).isEqualTo(perez);
    assertThat(r.get("contenido").get(1).get("dni").asText()).isEqualTo(dni);

    String conPuntos = dni.substring(0, 2) + "." + dni.substring(2, 5) + "." + dni.substring(5);
    JsonNode porDni = api.leer(api.get(admin, "/api/pacientes?buscar=" + conPuntos));
    assertThat(porDni.get("contenido")).hasSize(1);
    assertThat(porDni.get("contenido").get(0).get("id").asLong()).isEqualTo(perez);
  }

  @Test
  void paginacionDevuelveTamanoYTotal() throws Exception {
    String s = PacientesApi.apellidoUnico();
    for (int i = 0; i < 25; i++) {
      crear("N" + i, s, null);
    }
    JsonNode r = api.leer(api.get(admin, "/api/pacientes?buscar=" + s + "&pagina=1&tamano=10"));
    assertThat(r.get("contenido")).hasSize(10);
    assertThat(r.get("total").asInt()).isEqualTo(25);
    assertThat(r.get("pagina").asInt()).isEqualTo(1);
    assertThat(r.get("tamano").asInt()).isEqualTo(10);
    assertThat(
            api.leer(api.get(admin, "/api/pacientes?buscar=" + s + "&pagina=2&tamano=10"))
                .get("contenido"))
        .hasSize(5);
  }

  @Test
  void tamanoSeAcotaAlMaximoYPorDefectoEsElConfigurado() throws Exception {
    String s = PacientesApi.apellidoUnico();
    for (int i = 0; i < 25; i++) {
      crear("N" + i, s, null);
    }
    JsonNode grande = api.leer(api.get(admin, "/api/pacientes?buscar=" + s + "&tamano=500"));
    assertThat(grande.get("tamano").asInt()).isEqualTo(100);
    assertThat(grande.get("contenido")).hasSize(25);
    JsonNode porDefecto = api.leer(api.get(admin, "/api/pacientes?buscar=" + s));
    assertThat(porDefecto.get("tamano").asInt()).isEqualTo(20);
    assertThat(porDefecto.get("contenido")).hasSize(20);
  }

  @Test
  void paginaONegativosSon400() throws Exception {
    api.get(admin, "/api/pacientes?pagina=-1")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.codigo").value("DATOS_INVALIDOS"));
    api.get(admin, "/api/pacientes?tamano=-5")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.codigo").value("DATOS_INVALIDOS"));
  }

  @Test
  void inactivosSeExcluyenSalvoIncluirInactivos() throws Exception {
    String s = PacientesApi.apellidoUnico();
    long activo = crear("Ana", s + "A", null);
    long baja = crear("Beto", s + "B", null);
    api.delete(admin, baja).andExpect(status().isNoContent());

    JsonNode normal = api.leer(api.get(admin, "/api/pacientes?buscar=" + s));
    assertThat(normal.get("total").asInt()).isEqualTo(1);
    assertThat(normal.get("contenido").get(0).get("id").asLong()).isEqualTo(activo);
    JsonNode todos =
        api.leer(api.get(admin, "/api/pacientes?buscar=" + s + "&incluirInactivos=true"));
    assertThat(todos.get("total").asInt()).isEqualTo(2);
    assertThat(todos.get("contenido").get(1).get("activo").asBoolean()).isFalse();
  }

  @Test
  void busquedaAuditaCantidadSinElTermino() throws Exception {
    String s = PacientesApi.apellidoUnico();
    crear("Ana", s, null);
    long antes =
        jdbc.queryForObject(
            "SELECT count(*) FROM auditoria_log WHERE accion = 'PACIENTE_BUSCA'", Long.class);
    api.get(asistente, "/api/pacientes?buscar=" + s).andExpect(status().isOk());
    Map<String, Object> fila =
        jdbc.queryForMap(
            "SELECT usuario_id, recurso_id, detalle::text AS detalle,"
                + " detalle->>'resultados' AS resultados, detalle->>'tipo' AS tipo"
                + " FROM auditoria_log WHERE accion = 'PACIENTE_BUSCA' ORDER BY id DESC LIMIT 1");
    assertThat(
            jdbc.queryForObject(
                "SELECT count(*) FROM auditoria_log WHERE accion = 'PACIENTE_BUSCA'", Long.class))
        .isEqualTo(antes + 1);
    assertThat(fila.get("usuario_id")).isEqualTo(asistente.usuarioId());
    assertThat(fila.get("recurso_id")).isNull();
    assertThat(fila.get("resultados")).isEqualTo("1");
    assertThat(fila.get("tipo")).isEqualTo("TEXTO");
    assertThat((String) fila.get("detalle")).doesNotContain(s);

    api.get(admin, "/api/pacientes?buscar=30123456").andExpect(status().isOk());
    assertThat(
            jdbc.queryForObject(
                "SELECT detalle->>'tipo' FROM auditoria_log WHERE accion = 'PACIENTE_BUSCA'"
                    + " ORDER BY id DESC LIMIT 1",
                String.class))
        .isEqualTo("DNI");
  }
}
