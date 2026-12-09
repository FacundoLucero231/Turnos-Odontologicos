package com.globalodontologia.infrastructure.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Propiedades operativas configurables del módulo de autenticación (design.md «Valores operativos
 * configurables», regla 18 / PQ-07): sus valores son Suposición hasta validar con el piloto, por lo
 * que se declaran en {@code application.yml} con valores por defecto en lugar de quedar
 * hardcodeados en el código.
 *
 * <p>Prefijo {@code app.auth}:
 *
 * <ul>
 *   <li>{@code app.auth.rate-limit.max-attempts} — intentos máximos de login por ventana (5).
 *   <li>{@code app.auth.rate-limit.window-seconds} — duración de la ventana fija (60 s).
 *   <li>{@code app.auth.password.min-length} — longitud mínima de la contraseña (8).
 *   <li>{@code app.auth.usuarios-iniciales.admin-password} / {@code asistente-password} —
 *       contraseñas iniciales opcionales de los usuarios sembrados (decisión 2026-12-09).
 * </ul>
 *
 * <p>La expiración de sesión no vive acá: es propiedad del contenedor ({@code
 * server.servlet.session.timeout}, ver D1).
 */
@ConfigurationProperties(prefix = "app.auth")
public class AuthProperties {

  private RateLimit rateLimit = new RateLimit();

  private Password password = new Password();

  private UsuariosIniciales usuariosIniciales = new UsuariosIniciales();

  public RateLimit getRateLimit() {
    return rateLimit;
  }

  public void setRateLimit(RateLimit rateLimit) {
    this.rateLimit = rateLimit;
  }

  public Password getPassword() {
    return password;
  }

  public void setPassword(Password password) {
    this.password = password;
  }

  public UsuariosIniciales getUsuariosIniciales() {
    return usuariosIniciales;
  }

  public void setUsuariosIniciales(UsuariosIniciales usuariosIniciales) {
    this.usuariosIniciales = usuariosIniciales;
  }

  /** Ventana fija de rate limit de login (D4). */
  public static class RateLimit {

    /** Intentos máximos por ventana antes de responder 429 (spec: 5). */
    private int maxAttempts;

    /** Duración de la ventana en segundos (spec: 60). */
    private long windowSeconds;

    public int getMaxAttempts() {
      return maxAttempts;
    }

    public void setMaxAttempts(int maxAttempts) {
      this.maxAttempts = maxAttempts;
    }

    public long getWindowSeconds() {
      return windowSeconds;
    }

    public void setWindowSeconds(long windowSeconds) {
      this.windowSeconds = windowSeconds;
    }
  }

  /** Reglas de validación de contraseñas. */
  public static class Password {

    /** Longitud mínima exigida al crear/cambiar contraseña (spec: 8). */
    private int minLength;

    public int getMinLength() {
      return minLength;
    }

    public void setMinLength(int minLength) {
      this.minLength = minLength;
    }
  }

  /**
   * Contraseñas iniciales de los usuarios sembrados por V002/V006 (decisión 2026-12-09, regla 18):
   * llegan de {@code ADMIN_INITIAL_PASSWORD} / {@code ASISTENTE_INITIAL_PASSWORD}, son opcionales y
   * nunca se loguean. Sin {@code toString} a propósito.
   */
  public static class UsuariosIniciales {

    private String adminPassword;

    private String asistentePassword;

    public String getAdminPassword() {
      return adminPassword;
    }

    public void setAdminPassword(String adminPassword) {
      this.adminPassword = adminPassword;
    }

    public String getAsistentePassword() {
      return asistentePassword;
    }

    public void setAsistentePassword(String asistentePassword) {
      this.asistentePassword = asistentePassword;
    }
  }
}
