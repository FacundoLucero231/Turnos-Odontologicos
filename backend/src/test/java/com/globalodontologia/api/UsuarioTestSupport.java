package com.globalodontologia.api;

import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

/**
 * Soporte de tests de autenticación: crea usuarios propios (dentro de la transacción del test, que
 * se revierte) con una contraseña conocida, de modo que ningún test dependa del estado mutable del
 * admin sembrado en la base de desarrollo compartida (su contraseña y su flag {@code
 * debe_cambiar_password} cambian en uso real).
 */
final class UsuarioTestSupport {

  /**
   * Contraseña en claro de todos los usuarios que crea este soporte. Es un fixture exclusivo de los
   * tests (no coincide con ninguna credencial real ni con el seed, que no publica contraseñas).
   */
  static final String PASSWORD = "Fixture-Test-2026";

  /** Hash BCrypt de {@link #PASSWORD}, generado una vez por JVM: ningún hash queda en el repo. */
  private static final String HASH_PASSWORD = new BCryptPasswordEncoder().encode(PASSWORD);

  private UsuarioTestSupport() {}

  /** Crea un usuario con email único y devuelve ese email. */
  static String crearUsuario(
      JdbcTemplate jdbc, String rol, boolean activo, boolean debeCambiarPassword) {
    String email = "test-" + UUID.randomUUID() + "@globalodontologia.test";
    jdbc.update(
        "INSERT INTO usuario (email, password_hash, nombre, rol, activo, debe_cambiar_password)"
            + " VALUES (?, ?, 'Usuario de prueba', ?::rol, ?, ?)",
        email,
        HASH_PASSWORD,
        rol,
        activo,
        debeCambiarPassword);
    return email;
  }

  /** Usuario ADMIN activo con el flag de cambio de contraseña indicado. */
  static String crearAdmin(JdbcTemplate jdbc, boolean debeCambiarPassword) {
    return crearUsuario(jdbc, "ADMIN", true, debeCambiarPassword);
  }
}
