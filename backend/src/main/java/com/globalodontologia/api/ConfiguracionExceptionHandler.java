package com.globalodontologia.api;

import com.globalodontologia.domain.ConfiguracionConflictoException;
import com.globalodontologia.domain.ConfiguracionInvalidaException;
import com.globalodontologia.domain.ConfiguracionNoEncontradaException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Traduce los errores de negocio de la configuración de agenda (C-06 D1) a ProblemDetail RFC 9457
 * con {@code codigo} de dominio. Archivo propio para no mezclarse con {@link ApiExceptionHandler}.
 */
@RestControllerAdvice
public class ConfiguracionExceptionHandler {

  @ExceptionHandler(ConfiguracionInvalidaException.class)
  public ProblemDetail invalida(ConfiguracionInvalidaException e, HttpServletRequest request) {
    return problema(
        HttpStatus.BAD_REQUEST, "Configuración inválida", "CONFIGURACION_INVALIDA", e, request);
  }

  @ExceptionHandler(ConfiguracionNoEncontradaException.class)
  public ProblemDetail noEncontrada(
      ConfiguracionNoEncontradaException e, HttpServletRequest request) {
    return problema(
        HttpStatus.NOT_FOUND,
        "Recurso de configuración no encontrado",
        "CONFIGURACION_NO_ENCONTRADA",
        e,
        request);
  }

  @ExceptionHandler(ConfiguracionConflictoException.class)
  public ProblemDetail conflicto(ConfiguracionConflictoException e, HttpServletRequest request) {
    ProblemDetail problema =
        problema(HttpStatus.CONFLICT, "Conflicto de configuración", e.codigo(), e, request);
    if (!e.conflicto().isEmpty()) {
      problema.setProperty("conflicto", e.conflicto());
    }
    return problema;
  }

  private static ProblemDetail problema(
      HttpStatus estado, String titulo, String codigo, Exception e, HttpServletRequest request) {
    ProblemDetail problema = ProblemDetail.forStatusAndDetail(estado, e.getMessage());
    problema.setTitle(titulo);
    problema.setProperty("codigo", codigo);
    problema.setProperty("instance", request.getRequestURI());
    return problema;
  }
}
