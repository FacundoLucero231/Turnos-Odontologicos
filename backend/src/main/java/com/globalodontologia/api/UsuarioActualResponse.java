package com.globalodontologia.api;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.globalodontologia.domain.UsuarioSesion;

/**
 * Respuesta de {@code GET /api/auth/me} (spec auth-rbac «Usuario actual»): id, email, rol y flag de
 * cambio obligatorio del usuario autenticado. Nunca incluye el hash de contraseña.
 */
public record UsuarioActualResponse(
    long id,
    String email,
    String rol,
    @JsonProperty("debe_cambiar_password") boolean debeCambiarPassword) {

  /** Adaptador desde el principal de sesión ya autenticado. */
  public static UsuarioActualResponse desde(UsuarioSesion usuario) {
    return new UsuarioActualResponse(
        usuario.id(), usuario.email(), usuario.rol().name(), usuario.debeCambiarPassword());
  }
}
