package com.globalodontologia.api;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.globalodontologia.domain.UsuarioSesion;

/**
 * Respuesta de {@code POST /api/auth/login} (spec: 200 con rol y flag de cambio obligatorio).
 *
 * <p>El nombre del campo del flag es literal de la spec ({@code debe_cambiar_password}); no se
 * expone email ni hash — el identity del usuario lo devuelve {@code GET /api/auth/me} (tarea 2.5).
 */
public record LoginResponse(
    String rol, @JsonProperty("debe_cambiar_password") boolean debeCambiarPassword) {

  /** Adaptador desde el principal de sesión ya autenticado. */
  public static LoginResponse desde(UsuarioSesion usuario) {
    return new LoginResponse(usuario.rol().name(), usuario.debeCambiarPassword());
  }
}
