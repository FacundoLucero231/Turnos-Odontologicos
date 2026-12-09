package com.globalodontologia.domain;

/**
 * Credenciales de login inválidas (RN-33): email inexistente, contraseña incorrecta o usuario
 * inactivo lanzan siempre esta misma excepción, de modo que la respuesta HTTP sea idéntica en todos
 * los casos y no se filtre si el email está registrado.
 */
public class CredencialesInvalidasException extends RuntimeException {

  private static final String MENSAJE = "Email o contraseña incorrectos.";

  public CredencialesInvalidasException() {
    super(MENSAJE);
  }
}
