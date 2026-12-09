package com.globalodontologia.domain;

/**
 * Rate limit de login excedido (spec auth-rbac «Rate limiting de login», SU-08 / RN-33): se superó
 * el máximo de intentos por combinación IP + email dentro de la ventana configurada.
 *
 * <p>La capa HTTP lo traduce en 429 ProblemDetail <b>sin validar credenciales</b> — el corte ocurre
 * antes de tocar el hash BCrypt.
 */
public class LimiteIntentosExcedidoException extends RuntimeException {

  public LimiteIntentosExcedidoException() {
    super("Demasiados intentos de acceso. Intenta de nuevo más tarde.");
  }
}
