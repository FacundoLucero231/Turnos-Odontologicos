package com.globalodontologia.api;

import com.globalodontologia.domain.AccesoDenegadoException;
import com.globalodontologia.domain.ClaveExternaRequeridaException;
import com.globalodontologia.domain.DatosTurnoInvalidosException;
import com.globalodontologia.domain.ReferenciaTurnoNoEncontradaException;
import com.globalodontologia.domain.TurnoRechazadoException;
import com.globalodontologia.domain.TurnoSolapadoException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Errores de la API de turnos como ProblemDetail RFC 9457 con {@code codigo} de dominio (C-10
 * design D1). Acotado a {@link TurnoController}.
 */
@RestControllerAdvice(assignableTypes = {TurnoController.class, BloqueoController.class})
public class TurnoExceptionHandler {

  @ExceptionHandler(DatosTurnoInvalidosException.class)
  public ProblemDetail datosInvalidos(DatosTurnoInvalidosException e, HttpServletRequest request) {
    ProblemDetail p =
        problema(
            HttpStatus.BAD_REQUEST, "Datos inválidos", "DATOS_INVALIDOS", e.getMessage(), request);
    p.setProperty("campos", e.getCampos());
    return p;
  }

  @ExceptionHandler(AccesoDenegadoException.class)
  public ProblemDetail accesoDenegado(AccesoDenegadoException e, HttpServletRequest request) {
    return problema(
        HttpStatus.FORBIDDEN, "Acceso denegado", "ACCESO_DENEGADO", e.getMessage(), request);
  }

  @ExceptionHandler(ClaveExternaRequeridaException.class)
  public ProblemDetail claveRequerida(
      ClaveExternaRequeridaException e, HttpServletRequest request) {
    return problema(
        HttpStatus.BAD_REQUEST,
        "Clave externa requerida",
        "CLAVE_EXTERNA_REQUERIDA",
        "clave_externa es obligatoria para crear o reprogramar un turno",
        request);
  }

  @ExceptionHandler(ReferenciaTurnoNoEncontradaException.class)
  public ProblemDetail noEncontrado(
      ReferenciaTurnoNoEncontradaException e, HttpServletRequest request) {
    return problema(HttpStatus.NOT_FOUND, "No encontrado", e.getCodigo(), e.getMessage(), request);
  }

  @ExceptionHandler(TurnoRechazadoException.class)
  public ProblemDetail rechazado(TurnoRechazadoException e, HttpServletRequest request) {
    return problema(HttpStatus.CONFLICT, "Turno rechazado", e.getCodigo(), e.getMessage(), request);
  }

  @ExceptionHandler(TurnoSolapadoException.class)
  public ProblemDetail solapado(TurnoSolapadoException e, HttpServletRequest request) {
    ProblemDetail p =
        problema(HttpStatus.CONFLICT, "Turno solapado", "TURNO_SOLAPADO", e.getMessage(), request);
    if (e.getConflicto() != null) {
      p.setProperty("conflicto", TurnoResponse.desde(e.getConflicto(), null));
    }
    return p;
  }

  private static ProblemDetail problema(
      HttpStatus estado, String titulo, String codigo, String detalle, HttpServletRequest request) {
    ProblemDetail p = ProblemDetail.forStatusAndDetail(estado, detalle);
    p.setTitle(titulo);
    p.setProperty("codigo", codigo);
    p.setProperty("instance", request.getRequestURI());
    return p;
  }
}
