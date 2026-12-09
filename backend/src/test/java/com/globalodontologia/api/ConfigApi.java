package com.globalodontologia.api;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.globalodontologia.api.SesionTestSupport.Sesion;
import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** Soporte de los tests de la API de configuración (C-06): ejecuta requests con sesión ADMIN. */
final class ConfigApi {

  private final MockMvc mvc;
  private final ObjectMapper json;

  ConfigApi(MockMvc mvc, ObjectMapper json) {
    this.mvc = mvc;
    this.json = json;
  }

  ResultActions get(Sesion s, String url) throws Exception {
    return mvc.perform(MockMvcRequestBuilders.get(url).session(s.http()));
  }

  ResultActions post(Sesion s, String url, Map<String, Object> cuerpo) throws Exception {
    return mvc.perform(
        MockMvcRequestBuilders.post(url)
            .session(s.http())
            .with(csrf().asHeader())
            .contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(cuerpo)));
  }

  ResultActions put(Sesion s, String url, Map<String, Object> cuerpo) throws Exception {
    return mvc.perform(
        MockMvcRequestBuilders.put(url)
            .session(s.http())
            .with(csrf().asHeader())
            .contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(cuerpo)));
  }

  JsonNode leer(ResultActions r) throws Exception {
    return json.readTree(r.andReturn().getResponse().getContentAsString());
  }
}
