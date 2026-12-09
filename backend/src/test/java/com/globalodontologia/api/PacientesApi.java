package com.globalodontologia.api;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.globalodontologia.api.SesionTestSupport.Sesion;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** Soporte de los tests de la API de pacientes: arma cuerpos JSON y ejecuta requests. */
final class PacientesApi {

  private final MockMvc mvc;
  private final ObjectMapper json;

  PacientesApi(MockMvc mvc, ObjectMapper json) {
    this.mvc = mvc;
    this.json = json;
  }

  /** DNI aleatorio de 8 dígitos (sin colisión práctica entre corridas). */
  static String dniAleatorio() {
    return String.valueOf(ThreadLocalRandom.current().nextInt(10_000_000, 99_999_999));
  }

  /** Apellido único para búsquedas aisladas de la base compartida. */
  static String apellidoUnico() {
    return "zz" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
  }

  /** Cuerpo de alta mínimo válido (con clave_externa nueva y teléfono). */
  static Map<String, Object> nuevo() {
    Map<String, Object> cuerpo = new LinkedHashMap<>();
    cuerpo.put("clave_externa", "k-" + UUID.randomUUID());
    cuerpo.put("nombre", "Ana");
    cuerpo.put("apellido", apellidoUnico());
    cuerpo.put("telefono", "11 5555-1234");
    return cuerpo;
  }

  ResultActions post(Sesion s, Map<String, Object> cuerpo) throws Exception {
    return mvc.perform(
        MockMvcRequestBuilders.post("/api/pacientes")
            .session(s.http())
            .with(csrf().asHeader())
            .contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(cuerpo)));
  }

  ResultActions put(Sesion s, long id, Map<String, Object> cuerpo) throws Exception {
    return mvc.perform(
        MockMvcRequestBuilders.put("/api/pacientes/" + id)
            .session(s.http())
            .with(csrf().asHeader())
            .contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(cuerpo)));
  }

  ResultActions get(Sesion s, String url) throws Exception {
    return mvc.perform(MockMvcRequestBuilders.get(url).session(s.http()));
  }

  ResultActions delete(Sesion s, long id) throws Exception {
    return mvc.perform(
        MockMvcRequestBuilders.delete("/api/pacientes/" + id)
            .session(s.http())
            .with(csrf().asHeader()));
  }

  ResultActions reactivar(Sesion s, long id) throws Exception {
    return mvc.perform(
        MockMvcRequestBuilders.post("/api/pacientes/" + id + "/reactivar")
            .session(s.http())
            .with(csrf().asHeader()));
  }

  /** Da de alta y devuelve el id (afirma 201 por contrato del llamador). */
  long crear(Sesion s, Map<String, Object> cuerpo) throws Exception {
    String respuesta = post(s, cuerpo).andReturn().getResponse().getContentAsString();
    return json.readTree(respuesta).get("id").asLong();
  }

  JsonNode leer(ResultActions r) throws Exception {
    return json.readTree(r.andReturn().getResponse().getContentAsString());
  }
}
