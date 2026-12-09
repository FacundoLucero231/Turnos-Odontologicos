package com.globalodontologia.domain;

/**
 * Roles del personal con cuenta de acceso (matriz RBAC de {@code
 * knowledge-base/03_actores_y_roles.md}).
 *
 * <p>Solo ADMIN y ASISTENTE: el Paciente no tiene cuenta (PQ-09) y no existe el rol «recepcionista»
 * (regla dura 5 / DD-02). Agregar un rol exige una decisión nueva.
 */
public enum Rol {
  ADMIN,
  ASISTENTE;

  /** Autoridad Spring Security del rol (RN-30: denegación por defecto salvo permiso explícito). */
  public String autoridad() {
    return "ROLE_" + name();
  }
}
