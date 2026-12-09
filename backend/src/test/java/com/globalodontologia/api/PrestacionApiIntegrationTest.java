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

/** Tareas 2.1-2.3 (spec agenda-config «Catálogo de prestaciones administrable» y auditoría). */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@TestPropertySource(properties = "app.auth.rate-limit.max-attempts=1000")
class PrestacionApiIntegrationTest {

  @Autowired private MockMvc mockMvc;
  @Autowired private ObjectMapper json;
  @Autowired private JdbcTemplate jdbc;

  private ConfigApi api;
  private Sesion admin;

  @BeforeEach
  void preparar() {
    api = new ConfigApi(mockMvc, json);
    admin = SesionTestSupport.sesion(jdbc, Rol.ADMIN);
  }

  private static Map<String, Object> cuerpo(String nombre, int duracion) {
    Map<String, Object> c = new LinkedHashMap<>();
    c.put("nombre", nombre);
    c.put("duracion_min", duracion);
    c.put("precio", 15000.50);
    c.put("requiere_presupuesto", false);
    return c;
  }

  private static String nombreUnico() {
    return "Prestación " + UUID.randomUUID();
  }

  private long contarPorNombre(String nombre) {
    return jdbc.queryForObject(
        "SELECT count(*) FROM prestacion WHERE nombre = ?", Long.class, nombre);
  }

  @Test
  void altaValidaDevuelve201ActivaYAudita() throws Exception {
    String nombre = nombreUnico();
    JsonNode creada =
        api.leer(
            api.post(admin, "/api/prestaciones", cuerpo(nombre, 30))
                .andExpect(status().isCreated()));
    assertThat(creada.get("nombre").asText()).isEqualTo(nombre);
    assertThat(creada.get("duracion_min").asInt()).isEqualTo(30);
    assertThat(creada.get("activa").asBoolean()).isTrue();

    long id = creada.get("id").asLong();
    Map<String, Object> fila =
        jdbc.queryForMap(
            "SELECT usuario_id, recurso_id FROM auditoria_log WHERE accion = 'CONFIG_ALTA'"
                + " AND recurso = 'prestacion' AND recurso_id = ?",
            id);
    assertThat(((Number) fila.get("usuario_id")).longValue()).isEqualTo(admin.usuarioId());
  }

  @Test
  void duracionNoPositivaOFaltanteRechazadaCon400SinCrear() throws Exception {
    for (int duracion : new int[] {0, -5}) {
      String nombre = nombreUnico();
      api.post(admin, "/api/prestaciones", cuerpo(nombre, duracion))
          .andExpect(status().isBadRequest())
          .andExpect(jsonPath("$.codigo").value("CONFIGURACION_INVALIDA"));
      assertThat(contarPorNombre(nombre)).isZero();
    }
    Map<String, Object> sinDuracion = new LinkedHashMap<>();
    sinDuracion.put("nombre", nombreUnico());
    api.post(admin, "/api/prestaciones", sinDuracion).andExpect(status().isBadRequest());
    Map<String, Object> sinNombre = new LinkedHashMap<>();
    sinNombre.put("duracion_min", 20);
    api.post(admin, "/api/prestaciones", sinNombre).andExpect(status().isBadRequest());
  }

  @Test
  void nombreDuplicadoRechazadoCon409SinFilaExtra() throws Exception {
    String nombre = nombreUnico();
    api.post(admin, "/api/prestaciones", cuerpo(nombre, 30)).andExpect(status().isCreated());
    api.post(admin, "/api/prestaciones", cuerpo(nombre, 45))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.codigo").value("PRESTACION_DUPLICADA"));
    assertThat(contarPorNombre(nombre)).isEqualTo(1);
  }

  @Test
  void edicionActualizaCamposYAuditaConAntesDespues() throws Exception {
    String nombre = nombreUnico();
    long id = api.leer(api.post(admin, "/api/prestaciones", cuerpo(nombre, 30))).get("id").asLong();

    JsonNode editada =
        api.leer(
            api.put(admin, "/api/prestaciones/" + id, cuerpo(nombre, 50))
                .andExpect(status().isOk()));
    assertThat(editada.get("duracion_min").asInt()).isEqualTo(50);
    Integer enBase =
        jdbc.queryForObject("SELECT duracion_min FROM prestacion WHERE id = ?", Integer.class, id);
    assertThat(enBase).isEqualTo(50);

    String detalle =
        jdbc.queryForObject(
            "SELECT detalle::text FROM auditoria_log WHERE accion = 'CONFIG_EDITA'"
                + " AND recurso = 'prestacion' AND recurso_id = ?",
            String.class,
            id);
    JsonNode d = json.readTree(detalle);
    assertThat(d.get("antes").get("duracion_min").asInt()).isEqualTo(30);
    assertThat(d.get("despues").get("duracion_min").asInt()).isEqualTo(50);
  }

  @Test
  void edicionConNombreDeOtraEs409PeroConElPropioEs200() throws Exception {
    String a = nombreUnico();
    String b = nombreUnico();
    api.post(admin, "/api/prestaciones", cuerpo(a, 30)).andExpect(status().isCreated());
    long idB = api.leer(api.post(admin, "/api/prestaciones", cuerpo(b, 30))).get("id").asLong();
    api.put(admin, "/api/prestaciones/" + idB, cuerpo(a, 30)).andExpect(status().isConflict());
    api.put(admin, "/api/prestaciones/" + idB, cuerpo(b, 35)).andExpect(status().isOk());
  }

  @Test
  void putConIdInexistenteDevuelve404SinCambios() throws Exception {
    api.put(admin, "/api/prestaciones/999999999", cuerpo(nombreUnico(), 30))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.codigo").value("CONFIGURACION_NO_ENCONTRADA"));
  }

  @Test
  void bajaLogicaDejaLaFilaInactivaYFueraDelFiltroDeActivas() throws Exception {
    String nombre = nombreUnico();
    long id = api.leer(api.post(admin, "/api/prestaciones", cuerpo(nombre, 30))).get("id").asLong();
    Map<String, Object> baja = cuerpo(nombre, 30);
    baja.put("activa", false);
    api.put(admin, "/api/prestaciones/" + id, baja)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.activa").value(false));

    assertThat(contarPorNombre(nombre)).isEqualTo(1);
    assertThat(nombresDe("/api/prestaciones?activa=true")).doesNotContain(nombre);
    assertThat(nombresDe("/api/prestaciones?activa=false")).contains(nombre);
    assertThat(nombresDe("/api/prestaciones")).contains(nombre);
  }

  @Test
  void listaIncluyeElCatalogoDelSeed() throws Exception {
    assertThat(nombresDe("/api/prestaciones?activa=true")).isNotEmpty();
  }

  private java.util.List<String> nombresDe(String url) throws Exception {
    JsonNode lista = api.leer(api.get(admin, url).andExpect(status().isOk()));
    java.util.List<String> nombres = new java.util.ArrayList<>();
    lista.forEach(n -> nombres.add(n.get("nombre").asText()));
    return nombres;
  }
}
