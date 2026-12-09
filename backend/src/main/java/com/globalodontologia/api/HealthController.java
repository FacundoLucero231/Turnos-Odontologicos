package com.globalodontologia.api;

import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Sonda de liveness del backend (spec health-check): {@code GET /api/health} responde 200 sin
 * requerir autenticación. Sin Spring Actuator para no exponer endpoints por defecto (design,
 * decisión 3).
 */
@RestController
public class HealthController {

  @GetMapping("/api/health")
  public Map<String, String> health() {
    return Map.of("status", "ok");
  }
}
