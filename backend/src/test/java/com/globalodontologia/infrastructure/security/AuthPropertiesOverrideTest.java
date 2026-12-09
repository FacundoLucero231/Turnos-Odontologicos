package com.globalodontologia.infrastructure.security;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

/**
 * Triangulación de la tarea 1.3 (regla 18 / PQ-07): los valores operativos son configurables de
 * verdad — un override en la capa de propiedades debe reemplazar los defaults de application.yml.
 */
@SpringBootTest
@TestPropertySource(
    properties = {
      "app.auth.rate-limit.max-attempts=3",
      "app.auth.rate-limit.window-seconds=30",
      "app.auth.password.min-length=12"
    })
class AuthPropertiesOverrideTest {

  @Autowired private AuthProperties authProperties;

  @Test
  void overrideReemplazaLosDefaultsDeApplicationYml() {
    assertEquals(3, authProperties.getRateLimit().getMaxAttempts());
    assertEquals(30, authProperties.getRateLimit().getWindowSeconds());
    assertEquals(12, authProperties.getPassword().getMinLength());
  }
}
