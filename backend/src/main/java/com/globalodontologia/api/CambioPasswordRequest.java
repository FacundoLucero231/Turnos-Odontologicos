package com.globalodontologia.api;

/**
 * Cuerpo de {@code POST /api/auth/change-password} (spec auth-rbac «Cambio obligatorio de
 * contraseña»): la contraseña nueva deseada.
 */
public record CambioPasswordRequest(String password) {}
