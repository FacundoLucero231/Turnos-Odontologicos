package com.globalodontologia.infrastructure.persistence;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Repository;

/**
 * Eventos de autenticación (spec auth-rbac «Auditoría de accesos de login», «Cambio obligatorio de
 * contraseña» y «Intento denegado», design D5/D3 de C-03): {@code actor_tipo = 'USUARIO'}, recurso
 * {@code AUTH} para login/cambio o el recurso de negocio denegado, detalle JSONB con email e IP (y
 * ruta si aplica) y <b>nunca</b> la contraseña; {@code usuario_id} NULL cuando el email no existe.
 *
 * <p>Desde C-04 delega en {@link AuditService} —el único punto de escritura en {@code
 * auditoria_log} (design D4)—: este repositorio conserva su API pública ({@link #registrarEvento},
 * {@link #registrarAccesoDenegado} y las constantes {@code ACCION_*}) pero ya no tiene INSERT
 * directo ni serializador propio; solo arma el mapa de detalle y delega.
 */
@Repository
public class AuditoriaAuthRepository {

  /** Evento de login exitoso. */
  public static final String ACCION_LOGIN = AuditService.ACCION_LOGIN;

  /** Evento de login fallido (email inexistente, contraseña inválida o usuario inactivo). */
  public static final String ACCION_LOGIN_FALLIDO = AuditService.ACCION_LOGIN_FALLIDO;

  /** Evento de cambio de contraseña exitoso (D6). */
  public static final String ACCION_CAMBIO_PASSWORD = AuditService.ACCION_CAMBIO_PASSWORD;

  /** Intento de acceso denegado por RBAC (D3 / RN-30). */
  public static final String ACCION_ACCESO_DENEGADO = AuditService.ACCION_ACCESO_DENEGADO;

  private final AuditService auditoria;

  public AuditoriaAuthRepository(AuditService auditoria) {
    this.auditoria = auditoria;
  }

  /**
   * Registra un evento de autenticación en la auditoría (recurso {@code AUTH}).
   *
   * @param accion {@link #ACCION_LOGIN}, {@link #ACCION_LOGIN_FALLIDO} o {@link
   *     #ACCION_CAMBIO_PASSWORD}
   * @param usuarioId id del usuario implicado o {@code NULL} si el email no existe
   * @param email email implicado (queda en el detalle)
   * @param ip dirección del cliente (queda en el detalle); nunca se persiste la contraseña
   */
  public void registrarEvento(String accion, Long usuarioId, String email, String ip) {
    insertar(AuditService.RECURSO_AUTH, accion, usuarioId, detalle(email, ip, null));
  }

  /**
   * Registra un intento de acceso denegado por RBAC (D3): recurso de negocio intentado, actor de la
   * sesión y la ruta; nunca la contraseña.
   *
   * @param recurso nombre del recurso de la matriz o {@code DESCONOCIDO} si la ruta no mapeaba
   */
  public void registrarAccesoDenegado(
      String recurso, Long usuarioId, String email, String ip, String uri) {
    insertar(recurso, ACCION_ACCESO_DENEGADO, usuarioId, detalle(email, ip, uri));
  }

  /**
   * Delegación en el servicio compartido (C-04 / design D4): mismo comportamiento, otro mecanismo.
   */
  private void insertar(
      String recurso, String accion, Long usuarioId, Map<String, Object> detalle) {
    auditoria.registrar(
        AuditService.ActorTipo.USUARIO, usuarioId, accion, recurso, null, null, detalle);
  }

  /** Shape del detalle de auth (email e IP siempre; ruta solo si aplica) — sin contraseña. */
  private Map<String, Object> detalle(String email, String ip, String uri) {
    Map<String, Object> datos = new LinkedHashMap<>();
    datos.put("email", email);
    datos.put("ip", ip);
    if (uri != null) {
      datos.put("uri", uri);
    }
    return datos;
  }
}
