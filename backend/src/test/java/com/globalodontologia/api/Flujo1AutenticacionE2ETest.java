package com.globalodontologia.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

/**
 * Tarea 5.1 — flujo 1 completo (spec auth-rbac / KB 07 §Flujo 1) en un solo test E2E: login →
 * {@code me} → recurso protegido → logout → 401 con la misma sesión, verificando que la cadena
 * entera (BCrypt + sesión + barrera 428 + RBAC + invalidación) funciona de punta a punta sin
 * regresiones de los tests de C-01/C-02 (la suite completa se ejecuta junto con este test).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@TestPropertySource(properties = "app.auth.rate-limit.max-attempts=1000")
class Flujo1AutenticacionE2ETest {

  private static final String PASSWORD_ADMIN = UsuarioTestSupport.PASSWORD;

  @Autowired private MockMvc mockMvc;
  @Autowired private ObjectMapper objectMapper;
  @Autowired private JdbcTemplate jdbcTemplate;

  @Test
  void flujo1LoginMeRecursoProtegidoLogout401() throws Exception {
    // La barrera 428 (D6) exige el flag bajado para operar con normalidad en el flujo: el admin
    // propio del test nace con debe_cambiar_password = false.
    String emailAdmin = UsuarioTestSupport.crearAdmin(jdbcTemplate, false);

    // 1) Login: 200 con rol y flag de cambio.
    MvcResult login =
        mockMvc
            .perform(
                post("/api/auth/login")
                    .with(csrf().asHeader())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        "{\"email\":\""
                            + emailAdmin
                            + "\",\"password\":\""
                            + PASSWORD_ADMIN
                            + "\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.rol").value("ADMIN"))
            .andExpect(jsonPath("$.debe_cambiar_password").value(false))
            .andReturn();
    MockHttpSession session = (MockHttpSession) login.getRequest().getSession(false);
    assertThat(session).isNotNull();

    // 2) Usuario actual: 200 con id, email, rol y flag.
    MvcResult me =
        mockMvc
            .perform(get("/api/auth/me").session(session))
            .andExpect(status().isOk())
            .andReturn();
    JsonNode cuerpo = objectMapper.readTree(me.getResponse().getContentAsString());
    assertThat(cuerpo.get("email").asText()).isEqualTo(emailAdmin);
    assertThat(cuerpo.get("rol").asText()).isEqualTo("ADMIN");
    assertThat(cuerpo.get("id").asLong()).isPositive();

    // 3) Recurso protegido: el filtro RBAC deja pasar al ADMIN (jamás 401/403/428); la
    //    respuesta es del recurso (controlador real de agenda, C-10).
    MvcResult turnos = mockMvc.perform(get("/api/turnos").session(session)).andReturn();
    assertThat(turnos.getResponse().getStatus()).isNotIn(401, 403, 428);

    // 4) Logout: 200 e invalidación de la sesión en el servidor.
    mockMvc
        .perform(post("/api/auth/logout").with(csrf()).session(session))
        .andExpect(status().isOk());
    assertThat(session.isInvalid()).isTrue();

    // 5) Uso posterior con la misma sesión: 401 (flujo 1 / spec «Uso posterior al logout»).
    mockMvc.perform(get("/api/auth/me").session(session)).andExpect(status().isUnauthorized());

    // El health check público sigue exento de autenticación (C-01 sin regresiones).
    mockMvc.perform(get("/api/health")).andExpect(status().isOk());
  }
}
