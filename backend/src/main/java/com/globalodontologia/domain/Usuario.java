package com.globalodontologia.domain;

/**
 * Usuario del personal con cuenta de acceso (tabla {@code usuario} de V001). La baja es lógica
 * ({@code activo}) y la contraseña solo viaja como hash BCrypt (SU-08): nunca en claro.
 */
public record Usuario(
    long id,
    String email,
    String passwordHash,
    String nombre,
    Rol rol,
    boolean activo,
    boolean debeCambiarPassword) {

  /**
   * Marcador de «sin contraseña definida» que siembran V002 (admin) y V006 (asistente) en {@code
   * password_hash} (decisión 2026-12-09: el repo es público y no publica ninguna contraseña). No es
   * un hash BCrypt válido, así que no coincide con ninguna contraseña; la inicial la aplica {@code
   * UsuariosInicialesBootstrap} desde {@code ADMIN_INITIAL_PASSWORD} / {@code
   * ASISTENTE_INITIAL_PASSWORD}.
   */
  public static final String PASSWORD_SIN_DEFINIR = "!SIN-PASSWORD-USAR-ADMIN_INITIAL_PASSWORD";

  /** {@code true} si el usuario aún no tiene contraseña (hash nulo o marcador del seed). */
  public boolean sinPasswordDefinida() {
    return passwordHash == null || PASSWORD_SIN_DEFINIR.equals(passwordHash);
  }
}
