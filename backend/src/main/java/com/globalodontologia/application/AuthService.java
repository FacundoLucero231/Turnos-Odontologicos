package com.globalodontologia.application;

import com.globalodontologia.domain.ContrasenaInvalidaException;
import com.globalodontologia.domain.CredencialesInvalidasException;
import com.globalodontologia.domain.Usuario;
import com.globalodontologia.domain.UsuarioSesion;
import com.globalodontologia.infrastructure.persistence.AuditoriaAuthRepository;
import com.globalodontologia.infrastructure.persistence.UsuarioRepository;
import com.globalodontologia.infrastructure.security.AuthProperties;
import com.globalodontologia.infrastructure.security.LoginRateLimiter;
import java.time.Instant;
import java.util.Optional;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/**
 * Caso de uso de login del personal (spec auth-rbac «Login del personal»): verifica el hash BCrypt
 * (SU-08), exige {@code activo = true} y registra el acceso. También implementa el cambio
 * obligatorio de contraseña (D6).
 *
 * <p>Todos los fallos de login lanzan la misma {@link CredencialesInvalidasException} para que la
 * capa HTTP responda de forma genérica e idéntica (RN-33).
 */
@Service
public class AuthService {

  private final UsuarioRepository usuarioRepository;
  private final PasswordEncoder passwordEncoder;
  private final LoginRateLimiter rateLimiter;
  private final AuditoriaAuthRepository auditoria;
  private final AuthProperties authProperties;

  public AuthService(
      UsuarioRepository usuarioRepository,
      PasswordEncoder passwordEncoder,
      LoginRateLimiter rateLimiter,
      AuditoriaAuthRepository auditoria,
      AuthProperties authProperties) {
    this.usuarioRepository = usuarioRepository;
    this.passwordEncoder = passwordEncoder;
    this.rateLimiter = rateLimiter;
    this.auditoria = auditoria;
    this.authProperties = authProperties;
  }

  /**
   * Autentica email + contraseña contra el hash BCrypt almacenado.
   *
   * @param ip dirección del cliente para el rate limit por IP + email (D4); el intento se cuenta
   *     <b>antes</b> de validar credenciales, de modo que el 6º responde 429 sin tocar el hash
   * @throws com.globalodontologia.domain.LimiteIntentosExcedidoException si la ventana de intentos
   *     está agotada (429)
   * @throws CredencialesInvalidasException si el email no existe, la contraseña no coincide o el
   *     usuario está inactivo (mismo error en los tres casos, RN-33)
   */
  public UsuarioSesion login(String email, String password, String ip) {
    rateLimiter.registrarIntento(ip, email);

    Optional<Usuario> posibleUsuario = usuarioRepository.findByEmail(email);
    if (posibleUsuario.isEmpty()) {
      auditarFallo(null, email, ip);
    }

    Usuario usuario = posibleUsuario.get();

    // Sin contraseña definida (marcador del seed): falla sin invocar BCrypt, que solo loguearía
    // «Encoded password does not look like BCrypt» para un valor que nunca puede coincidir.
    if (usuario.sinPasswordDefinida()
        || password == null
        || !passwordEncoder.matches(password, usuario.passwordHash())) {
      auditarFallo(usuario.id(), email, ip);
    }

    if (!usuario.activo()) {
      auditarFallo(usuario.id(), email, ip);
    }

    usuarioRepository.actualizarUltimoAcceso(usuario.id(), Instant.now());
    auditoria.registrarEvento(AuditoriaAuthRepository.ACCION_LOGIN, usuario.id(), email, ip);
    return UsuarioSesion.desde(usuario);
  }

  /**
   * Cambia la contraseña del usuario autenticado (spec auth-rbac «Cambio obligatorio de
   * contraseña», D6): valida no vacía y longitud mínima configurable (regla 18 / PQ-07), re-hashea
   * con BCrypt, limpia {@code debe_cambiar_password}, audita y devuelve el principal actualizado
   * para refrescar la sesión.
   *
   * @throws ContrasenaInvalidaException si la contraseña está vacía o es más corta que el mínimo
   *     (400; el hash y el flag quedan sin cambios)
   */
  public UsuarioSesion cambiarPassword(UsuarioSesion usuario, String passwordNueva, String ip) {
    if (passwordNueva == null
        || passwordNueva.isBlank()
        || passwordNueva.length() < authProperties.getPassword().getMinLength()) {
      throw new ContrasenaInvalidaException();
    }

    usuarioRepository.actualizarPassword(usuario.id(), passwordEncoder.encode(passwordNueva));
    auditoria.registrarEvento(
        AuditoriaAuthRepository.ACCION_CAMBIO_PASSWORD, usuario.id(), usuario.email(), ip);
    return new UsuarioSesion(usuario.id(), usuario.email(), usuario.rol(), false);
  }

  /** D5: todo fallo de login deja fila {@code LOGIN_FALLIDO} antes de responder 401 (RN-33). */
  private void auditarFallo(Long usuarioId, String email, String ip) {
    auditoria.registrarEvento(AuditoriaAuthRepository.ACCION_LOGIN_FALLIDO, usuarioId, email, ip);
    throw new CredencialesInvalidasException();
  }
}
