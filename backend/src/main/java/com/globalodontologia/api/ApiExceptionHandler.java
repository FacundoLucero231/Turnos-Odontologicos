package com.globalodontologia.api;

import com.globalodontologia.domain.ContrasenaInvalidaException;
import com.globalodontologia.domain.CredencialesInvalidasException;
import com.globalodontologia.domain.LimiteIntentosExcedidoException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Manejador de errores HTTP de la API (design.md D7): traduce las excepciones de dominio a
 * ProblemDetail RFC 9457 con el {@code codigo} de dominio que el frontend parsea.
 *
 * <p>Las credenciales inválidas responden 401 con detalle fijo (RN-33): no se distingue email
 * inexistente, contraseña incorrecta ni usuario inactivo.
 */
@RestControllerAdvice
public class ApiExceptionHandler {

  private static final String DETALLE_CREDENCIALES = "Email o contraseña incorrectos.";

  /** RN-33: respuesta idéntica para cualquier motivo de fallo de login. */
  @ExceptionHandler(CredencialesInvalidasException.class)
  public ProblemDetail credencialesInvalidas(
      CredencialesInvalidasException excepcion, HttpServletRequest request) {
    ProblemDetail problema =
        ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, DETALLE_CREDENCIALES);
    problema.setTitle("Credenciales inválidas");
    problema.setProperty("codigo", "CREDENCIALES_INVALIDAS");
    problema.setProperty("instance", request.getRequestURI());
    return problema;
  }

  /** D4 / spec «Rate limiting de login»: ventana de intentos agotada → 429 ProblemDetail. */
  @ExceptionHandler(LimiteIntentosExcedidoException.class)
  public ProblemDetail limiteIntentosExcedido(
      LimiteIntentosExcedidoException excepcion, HttpServletRequest request) {
    ProblemDetail problema =
        ProblemDetail.forStatusAndDetail(HttpStatus.TOO_MANY_REQUESTS, excepcion.getMessage());
    problema.setTitle("Límite de intentos alcanzado");
    problema.setProperty("codigo", "LIMITE_INTENTOS");
    problema.setProperty("instance", request.getRequestURI());
    return problema;
  }

  /** Spec «Contraseña nueva vacía» / «corta»: validación de la contraseña → 400 sin cambios. */
  @ExceptionHandler(ContrasenaInvalidaException.class)
  public ProblemDetail contrasenaInvalida(
      ContrasenaInvalidaException excepcion, HttpServletRequest request) {
    ProblemDetail problema =
        ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, excepcion.getMessage());
    problema.setTitle("Contraseña inválida");
    problema.setProperty("codigo", "CONTRASENA_INVALIDA");
    problema.setProperty("instance", request.getRequestURI());
    return problema;
  }
}
