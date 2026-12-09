package com.globalodontologia.api;

import static org.assertj.core.api.Assertions.assertThat;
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
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

/**
 * Verificación de la tarea 2.3 (spec auth-rbac «Respuesta genérica sin enumeración de usuarios»,
 * RN-33): los tres motivos de fallo de login —contraseña inválida, email inexistente y usuario
 * inactivo— devuelven <b>status y cuerpo byte a byte idénticos</b>, para que un atacante no pueda
 * inferir qué emails están registrados.
 *
 * <p>Rate limit subido a 1000 (mismo contexto que {@code AuthLoginIntegrationTest}): el test
 * compara cuerpos, no ventanas — la ventana 5/60 real vive en {@code AuthRateLimitIntegrationTest}.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@TestPropertySource(properties = "app.auth.rate-limit.max-attempts=1000")
class AuthGenericErrorIntegrationTest {

  private static final String PASSWORD_ADMIN = UsuarioTestSupport.PASSWORD;
  private static final String PASSWORD_MALA = "contraseña-mala";

  @Autowired private MockMvc mockMvc;
  @Autowired private JdbcTemplate jdbcTemplate;

  /** Escenario «Email inexistente vs. contraseña inválida»: mismo status y mismo cuerpo. */
  @Test
  void falloPorContrasenaYFalloPorEmailInexistenteSonIdenticos() throws Exception {
    String respuestaContrasenaMala =
        loginFallido(UsuarioTestSupport.crearAdmin(jdbcTemplate, false), PASSWORD_MALA);
    String respuestaEmailInexistente =
        loginFallido("nadie-" + UUID.randomUUID() + "@consultorio.local", PASSWORD_ADMIN);

    assertThat(respuestaContrasenaMala).isEqualTo(respuestaEmailInexistente);
  }

  /** Triangulación del RN-33: el usuario inactivo también cae en la misma respuesta genérica. */
  @Test
  void falloPorUsuarioInactivoEsIdenticoALosDemas() throws Exception {
    String emailInactivo = crearUsuarioInactivo();

    String respuestaInactivo = loginFallido(emailInactivo, PASSWORD_ADMIN);
    String respuestaContrasenaMala =
        loginFallido(UsuarioTestSupport.crearAdmin(jdbcTemplate, false), PASSWORD_MALA);
    String respuestaEmailInexistente =
        loginFallido("otro-" + UUID.randomUUID() + "@consultorio.local", PASSWORD_MALA);

    assertThat(respuestaInactivo)
        .isEqualTo(respuestaContrasenaMala)
        .isEqualTo(respuestaEmailInexistente);
  }

  /** Ejecuta un login que debe fallar y devuelve status + cuerpo crudo de la respuesta. */
  private String loginFallido(String email, String password) throws Exception {
    MvcResult resultado =
        mockMvc
            .perform(
                post("/api/auth/login")
                    .with(csrf().asHeader())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
            .andExpect(status().isUnauthorized())
            .andReturn();
    return resultado.getResponse().getStatus()
        + "\n"
        + resultado.getResponse().getContentAsString();
  }

  /** Usuario inactivo propio con la contraseña fixture: solo falla por estar inactivo. */
  private String crearUsuarioInactivo() {
    return UsuarioTestSupport.crearUsuario(jdbcTemplate, "ADMIN", false, false);
  }
}
