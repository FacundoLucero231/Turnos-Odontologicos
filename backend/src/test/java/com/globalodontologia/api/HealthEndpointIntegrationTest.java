package com.globalodontologia.api;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/**
 * Triangulación del spec health-check contra el servidor HTTP real (puerto aleatorio), fuera del
 * MockMvc: además valida que la aplicación arranca.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class HealthEndpointIntegrationTest {

  @Autowired private TestRestTemplate restTemplate;

  @Test
  void getHealthResponde200EnHttpReal() {
    ResponseEntity<String> response = restTemplate.getForEntity("/api/health", String.class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
  }
}
