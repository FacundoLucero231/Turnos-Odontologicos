package com.globalodontologia.infrastructure.security;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;

/**
 * Verificación de la tarea 1.3 (design.md «Valores operativos configurables», regla 18 / PQ-07): la
 * app arranca leyendo de application.yml la expiración de sesión, la ventana y el máximo del rate
 * limit (5/60 s) y la longitud mínima de contraseña.
 */
@SpringBootTest
class AuthPropertiesContextTest {

  @Autowired private AuthProperties authProperties;

  @Autowired private Environment environment;

  /** Rate limit: máximo de intentos por ventana = 5 (spec auth-rbac, SU-08). */
  @Test
  void rateLimitMaxAttemptsSeLeeDeConfiguracion() {
    assertEquals(5, authProperties.getRateLimit().getMaxAttempts());
  }

  /** Rate limit: ventana fija = 60 segundos (spec auth-rbac, SU-08). */
  @Test
  void rateLimitWindowSecondsSeLeeDeConfiguracion() {
    assertEquals(60, authProperties.getRateLimit().getWindowSeconds());
  }

  /** Longitud mínima de contraseña = 8 (spec auth-rbac / D6). */
  @Test
  void minPasswordLengthSeLeeDeConfiguracion() {
    assertEquals(8, authProperties.getPassword().getMinLength());
  }

  /** Expiración de sesión declarada como propiedad configurable del contenedor (D1). */
  @Test
  void sessionTimeoutSeLeeDeConfiguracion() {
    assertEquals("30m", environment.getProperty("server.servlet.session.timeout"));
  }
}
