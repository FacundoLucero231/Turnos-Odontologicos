package com.globalodontologia.infrastructure.security;

import com.globalodontologia.infrastructure.persistence.AuditService;
import com.globalodontologia.infrastructure.persistence.UsuarioRepository;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Contraseñas iniciales de los usuarios sembrados (decisión 2026-12-09, regla 18): el repo es
 * público, así que V002/V006 siembran admin y asistente con el marcador inutilizable {@link
 * com.globalodontologia.domain.Usuario#PASSWORD_SIN_DEFINIR} y cada instalación define la
 * contraseña inicial por {@code ADMIN_INITIAL_PASSWORD} / {@code ASISTENTE_INITIAL_PASSWORD}.
 *
 * <p>Al arrancar, para cada usuario sembrado aplica el hash BCrypt del valor <b>solo si</b> el
 * usuario existe, sigue con {@code debe_cambiar_password = TRUE} y su hash es el marcador: nunca
 * pisa una contraseña ya definida ni toca otros usuarios, y es idempotente entre reinicios. El flag
 * de cambio obligatorio se conserva (el primer login fuerza el cambio) y cada aplicación queda en
 * {@code auditoria_log} con actor {@code SISTEMA}. Los valores nunca se loguean.
 */
@Component
public class UsuariosInicialesBootstrap implements ApplicationRunner {

  /** Email del ADMIN sembrado por V002. */
  public static final String EMAIL_ADMIN = "admin@consultorio.local";

  /** Email del ASISTENTE sembrado por V006. */
  public static final String EMAIL_ASISTENTE = "asistente@consultorio.local";

  private static final Logger LOG = LoggerFactory.getLogger(UsuariosInicialesBootstrap.class);

  /** Resultado de intentar aplicar una contraseña inicial. */
  public enum Resultado {
    /** Se aplicó el hash; el usuario puede iniciar sesión y debe cambiarla. */
    APLICADA,
    /** El usuario no existe o ya no está pendiente: no se tocó nada. */
    NO_APLICA,
    /** Usuario pendiente pero sin variable definida: sigue sin poder iniciar sesión. */
    SIN_VALOR,
    /** Valor más corto que el mínimo o no hasheable con BCrypt: no se aplicó. */
    INVALIDA
  }

  private final UsuarioRepository usuarioRepository;
  private final PasswordEncoder passwordEncoder;
  private final AuditService auditoria;
  private final AuthProperties authProperties;

  public UsuariosInicialesBootstrap(
      UsuarioRepository usuarioRepository,
      PasswordEncoder passwordEncoder,
      AuditService auditoria,
      AuthProperties authProperties) {
    this.usuarioRepository = usuarioRepository;
    this.passwordEncoder = passwordEncoder;
    this.auditoria = auditoria;
    this.authProperties = authProperties;
  }

  @Override
  @Transactional
  public void run(ApplicationArguments args) {
    AuthProperties.UsuariosIniciales iniciales = authProperties.getUsuariosIniciales();
    aplicarPasswordInicial(EMAIL_ADMIN, iniciales.getAdminPassword());
    aplicarPasswordInicial(EMAIL_ASISTENTE, iniciales.getAsistentePassword());
  }

  /**
   * Aplica la contraseña inicial al usuario indicado si sigue pendiente.
   *
   * @param email email del usuario sembrado
   * @param passwordInicial valor de la variable de entorno (puede ser {@code null} o vacío)
   * @return qué ocurrió; nunca lanza por un valor inválido (la app arranca igual)
   */
  @Transactional
  public Resultado aplicarPasswordInicial(String email, String passwordInicial) {
    Optional<Long> pendiente = usuarioRepository.idPendienteDePasswordInicial(email);
    if (pendiente.isEmpty()) {
      return Resultado.NO_APLICA;
    }
    if (passwordInicial == null || passwordInicial.isBlank()) {
      LOG.info(
          "Usuario inicial {} sin contraseña: no podrá iniciar sesión hasta definir"
              + " ADMIN_INITIAL_PASSWORD / ASISTENTE_INITIAL_PASSWORD (ver README).",
          email);
      return Resultado.SIN_VALOR;
    }
    int minimo = authProperties.getPassword().getMinLength();
    if (passwordInicial.length() < minimo) {
      LOG.warn(
          "Contraseña inicial de {} ignorada: es más corta que el mínimo de {} caracteres.",
          email,
          minimo);
      return Resultado.INVALIDA;
    }
    String hash;
    try {
      hash = passwordEncoder.encode(passwordInicial);
    } catch (IllegalArgumentException e) {
      // BCrypt rechaza contraseñas de más de 72 bytes: no se aplica y la app arranca igual.
      LOG.warn("Contraseña inicial de {} ignorada: no es válida para BCrypt.", email);
      return Resultado.INVALIDA;
    }
    long id = pendiente.get();
    if (!usuarioRepository.asignarPasswordInicial(id, hash)) {
      return Resultado.NO_APLICA;
    }
    auditoria.registrar(
        AuditService.ActorTipo.SISTEMA,
        null,
        AuditService.ACCION_PASSWORD_INICIAL,
        AuditService.RECURSO_AUTH,
        id,
        null,
        Map.of("email", email));
    LOG.info("Contraseña inicial aplicada a {} (deberá cambiarla en el primer login).", email);
    return Resultado.APLICADA;
  }
}
