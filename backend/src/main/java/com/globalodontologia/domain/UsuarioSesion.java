package com.globalodontologia.domain;

/**
 * Principal de la sesión del servidor (design.md D1): lo que porta el {@code Authentication}
 * después de autenticar. No incluye el hash de contraseña para que nunca quede guardado en la
 * sesión.
 *
 * <p><b>No es {@link java.io.Serializable} a propósito</b>: la sesión vive en memoria del proceso y
 * un reinicio del backend la cierra (D1 — sin persistencia de sesiones en el MVP).
 */
public record UsuarioSesion(long id, String email, Rol rol, boolean debeCambiarPassword) {

  /** Construye el principal a partir del usuario autenticado. */
  public static UsuarioSesion desde(Usuario usuario) {
    return new UsuarioSesion(
        usuario.id(), usuario.email(), usuario.rol(), usuario.debeCambiarPassword());
  }
}
