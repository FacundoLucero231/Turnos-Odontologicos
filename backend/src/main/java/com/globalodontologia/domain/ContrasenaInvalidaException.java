package com.globalodontologia.domain;

/**
 * Contraseña nueva inválida en el cambio obligatorio (spec auth-rbac «Contraseña nueva vacía» /
 * design D6): vacía, en blanco o por debajo de la longitud mínima configurable. La capa HTTP la
 * convierte en 400 {@code CONTRASENA_INVALIDA} sin tocar el hash ni el flag.
 */
public class ContrasenaInvalidaException extends RuntimeException {

  private static final String MENSAJE =
      "La contraseña no puede estar vacía ni ser más corta que la longitud mínima.";

  public ContrasenaInvalidaException() {
    super(MENSAJE);
  }
}
