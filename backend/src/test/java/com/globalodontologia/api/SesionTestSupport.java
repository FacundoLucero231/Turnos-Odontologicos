package com.globalodontologia.api;

import com.globalodontologia.domain.Rol;
import com.globalodontologia.domain.UsuarioSesion;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * Soporte de tests: crea un usuario propio (rollback del test) y devuelve una sesión forjada con
 * ese principal, sin depender del admin sembrado ni de su contraseña (que cambia en la base de
 * desarrollo).
 */
final class SesionTestSupport {

  /** Sesión de un usuario de prueba. */
  record Sesion(long usuarioId, MockHttpSession http) {}

  private SesionTestSupport() {}

  static Sesion sesion(JdbcTemplate jdbc, Rol rol) {
    String email = "test-" + UUID.randomUUID() + "@globalodontologia.test";
    Long id =
        jdbc.queryForObject(
            "INSERT INTO usuario (email, password_hash, nombre, rol, activo, debe_cambiar_password)"
                + " VALUES (?, 'hash-de-prueba', 'Usuario de prueba', '"
                + rol.name()
                + "', TRUE, FALSE) RETURNING id",
            Long.class,
            email);
    MockHttpSession session = new MockHttpSession();
    SecurityContext contexto = SecurityContextHolder.createEmptyContext();
    contexto.setAuthentication(
        new UsernamePasswordAuthenticationToken(
            new UsuarioSesion(id, email, rol, false),
            null,
            List.of(new SimpleGrantedAuthority("ROLE_" + rol.name()))));
    session.setAttribute("SPRING_SECURITY_CONTEXT", contexto);
    return new Sesion(id, session);
  }

  /** Sesión forjada con una autoridad arbitraria (p. ej. rol no soportado). */
  static MockHttpSession sesionConAutoridad(String autoridad) {
    MockHttpSession session = new MockHttpSession();
    SecurityContext contexto = SecurityContextHolder.createEmptyContext();
    contexto.setAuthentication(
        new UsernamePasswordAuthenticationToken(
            new UsuarioSesion(1L, "forjado@globalodontologia.test", Rol.ADMIN, false),
            null,
            List.of(new SimpleGrantedAuthority(autoridad))));
    session.setAttribute("SPRING_SECURITY_CONTEXT", contexto);
    return session;
  }

  /** Sesión forjada a nombre de un usuario ya persistido del rol dado (para tests sin rollback). */
  static Sesion sesionDeUsuarioExistente(JdbcTemplate jdbc, Rol rol) {
    Long id =
        jdbc.queryForObject(
            "SELECT id FROM usuario WHERE rol = '" + rol.name() + "' ORDER BY id LIMIT 1",
            Long.class);
    String email = jdbc.queryForObject("SELECT email FROM usuario WHERE id = ?", String.class, id);
    MockHttpSession session = new MockHttpSession();
    SecurityContext contexto = SecurityContextHolder.createEmptyContext();
    contexto.setAuthentication(
        new UsernamePasswordAuthenticationToken(
            new UsuarioSesion(id, email, rol, false),
            null,
            List.of(new SimpleGrantedAuthority("ROLE_" + rol.name()))));
    session.setAttribute("SPRING_SECURITY_CONTEXT", contexto);
    return new Sesion(id, session);
  }
}
