package com.globalodontologia.api;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

/**
 * Verificación de la tarea 2.2 (spec auth-rbac «Rate limiting de login»): 5 intentos por IP + email
 * y 429 en el sexto sin validar credenciales; la ventana expirada vuelve a evaluar.
 *
 * <p>La ventana se acorta a 20 s vía {@code app.auth.rate-limit.window-seconds} (regla 18: valor
 * configurable) para que el test de expiración no tarde 60 s; el mecanismo es el mismo que el de
 * producción (60 s declarados en {@code application.yml}).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@TestPropertySource(properties = "app.auth.rate-limit.window-seconds=20")
class AuthRateLimitIntegrationTest {

  private static final String PASSWORD_ADMIN = UsuarioTestSupport.PASSWORD;

  /** Ventana (20 s) + margen: garantiza que el intento posterior al 429 cae en ventana nueva. */
  private static final long ESPERA_VENTANA_MS = 20500;

  @Autowired private MockMvc mockMvc;
  @Autowired private JdbcTemplate jdbcTemplate;

  /** Escenario «Sexto intento fallido en la ventana»: 429 aunque la contraseña sea correcta. */
  @Test
  void sextoIntentoResponde429SinValidarCredenciales() throws Exception {
    String email = crearUsuarioActivo();

    for (int intento = 1; intento <= 5; intento++) {
      mockMvc
          .perform(login(email, "contraseña-mala-" + intento))
          .andExpect(status().isUnauthorized());
    }

    // Con la contraseña CORRECTA: si el límite no cortara antes de validar, esto sería 200.
    mockMvc.perform(login(email, PASSWORD_ADMIN)).andExpect(status().isTooManyRequests());
  }

  /**
   * Escenario «Ventana expirada»: tras esperar, el siguiente intento evalúa credenciales otra vez.
   */
  @Test
  void ventanaExpiradaVuelveAEvaluarCredenciales() throws Exception {
    String email = crearUsuarioActivo();

    for (int intento = 1; intento <= 5; intento++) {
      mockMvc.perform(login(email, PASSWORD_ADMIN)).andExpect(status().isOk());
    }
    mockMvc.perform(login(email, PASSWORD_ADMIN)).andExpect(status().isTooManyRequests());

    Thread.sleep(ESPERA_VENTANA_MS);

    mockMvc.perform(login(email, PASSWORD_ADMIN)).andExpect(status().isOk());
  }

  /** Triangulación: la clave del contador es IP + email — otro email no hereda el bloqueo. */
  @Test
  void otroEmailNoComparteElContador() throws Exception {
    String email = crearUsuarioActivo();
    agotarVentana(email, "127.0.0.1");

    mockMvc
        .perform(login("otro-" + UUID.randomUUID() + "@consultorio.local", PASSWORD_ADMIN))
        .andExpect(status().isUnauthorized());
  }

  /** Triangulación: la clave del contador es IP + email — otra IP no hereda el bloqueo. */
  @Test
  void otraIpNoComparteElContador() throws Exception {
    String email = crearUsuarioActivo();
    agotarVentana(email, "127.0.0.1");

    mockMvc
        .perform(login(email, PASSWORD_ADMIN).with(otraIp("10.9.8.7")))
        .andExpect(status().isOk());
  }

  /** Agota la ventana del combo IP + email con 5 fallos y verifica que el 6º responde 429. */
  private void agotarVentana(String email, String ip) throws Exception {
    for (int intento = 1; intento <= 5; intento++) {
      mockMvc
          .perform(login(email, "mala-" + intento).with(otraIp(ip)))
          .andExpect(status().isUnauthorized());
    }
    mockMvc
        .perform(login(email, "mala-6").with(otraIp(ip)))
        .andExpect(status().isTooManyRequests());
  }

  /** Usuario propio por test (email aleatorio) para que cada clave de rate limit esté aislada. */
  private String crearUsuarioActivo() {
    return UsuarioTestSupport.crearAdmin(jdbcTemplate, false);
  }

  private MockHttpServletRequestBuilder login(String email, String password) {
    return post("/api/auth/login")
        .with(csrf().asHeader())
        .contentType(MediaType.APPLICATION_JSON)
        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}");
  }

  private RequestPostProcessor otraIp(String ip) {
    return request -> {
      request.setRemoteAddr(ip);
      return request;
    };
  }
}
