package com.globalodontologia.api;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Spec health-check: {@code GET /api/health} responde 200 y no requiere autenticación (sonda de
 * liveness para compose y smoke test del proyecto).
 */
@SpringBootTest
@AutoConfigureMockMvc
class HealthControllerTest {

  @Autowired private MockMvc mockMvc;

  /** Escenario: "Backend operativo responde 200". */
  @Test
  void getHealthResponde200() throws Exception {
    mockMvc.perform(get("/api/health")).andExpect(status().isOk());
  }

  /**
   * Escenario: "Health sin autenticación" — sin credenciales ni token la respuesta es 200, sin
   * desafío 401/403 (sin cabecera WWW-Authenticate).
   */
  @Test
  void getHealthSinCredencialesResponde200SinDesafio() throws Exception {
    mockMvc
        .perform(get("/api/health"))
        .andExpect(status().isOk())
        .andExpect(header().doesNotExist("WWW-Authenticate"));
  }
}
