package com.globalodontologia.infrastructure.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Verificación de la tarea 1.2 (spec auth-rbac «Rutas públicas exentas de autenticación» + «Sesión
 * expirable con 401 en token inválido»): la allowlist pública deja pasar el health check sin token
 * y todo lo demás exige sesión (denegación por defecto, RN-30).
 */
@SpringBootTest
@AutoConfigureMockMvc
class SecurityConfigContextTest {

  @Autowired private MockMvc mockMvc;

  /** Escenario «Health check sin token»: 200 sin credenciales y sin desafío. */
  @Test
  void getHealthSinTokenResponde200() throws Exception {
    mockMvc
        .perform(get("/api/health"))
        .andExpect(status().isOk())
        .andExpect(header().doesNotExist("WWW-Authenticate"));
  }

  /** Escenario «Sin token» aplicado a un endpoint NO listado en la allowlist: 401. */
  @Test
  void endpointNoListadoSinSesionResponde401() throws Exception {
    mockMvc.perform(get("/api/turnos")).andExpect(status().isUnauthorized());
  }

  /** Triangulación de la denegación por defecto (RN-30): otro endpoint no listado → 401. */
  @Test
  void otroEndpointNoListadoSinSesionResponde401() throws Exception {
    mockMvc.perform(get("/api/pacientes")).andExpect(status().isUnauthorized());
  }

  /**
   * Triangulación de D2: CSRF activo — un POST sin token es rechazado aunque la ruta sea pública.
   */
  @Test
  void postLoginSinTokenCsrfResponde403() throws Exception {
    mockMvc.perform(post("/api/auth/login")).andExpect(status().isForbidden());
  }
}
