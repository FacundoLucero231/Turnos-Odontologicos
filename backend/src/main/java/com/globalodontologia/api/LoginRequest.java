package com.globalodontologia.api;

/**
 * Cuerpo de {@code POST /api/auth/login}: email y contraseña en claro (el hash solo vive en el
 * servidor). Sin anotaciones de validación: un cuerpo faltante o mal formado lo rechaza Jackson con
 * 400 antes de llegar al caso de uso.
 */
public record LoginRequest(String email, String password) {}
