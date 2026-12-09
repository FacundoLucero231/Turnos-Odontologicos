package com.globalodontologia.api;

import com.globalodontologia.domain.ClaveExternaRequeridaException;
import com.globalodontologia.domain.ConsentimientoNoConfiguradoException;
import com.globalodontologia.domain.DatosPacienteInvalidosException;
import com.globalodontologia.domain.DniDuplicadoException;
import com.globalodontologia.domain.PacienteNoEncontradoException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Errores de la API de pacientes como ProblemDetail RFC 9457 con {@code codigo} de dominio (design
 * D12). Se acota a {@link PacienteController} para no tocar el handler global de auth.
 */
@RestControllerAdvice(assignableTypes = PacienteController.class)
public class PacienteExceptionHandler {

  @ExceptionHandler(DatosPacienteInvalidosException.class)
  public ProblemDetail datosInvalidos(
      DatosPacienteInvalidosException e, HttpServletRequest request) {
    ProblemDetail p =
        problema(HttpStatus.BAD_REQUEST, "Datos inválidos", "DATOS_INVALIDOS", e, request);
    p.setProperty("campos", e.getCampos());
    return p;
  }

  @ExceptionHandler(ClaveExternaRequeridaException.class)
  public ProblemDetail claveRequerida(
      ClaveExternaRequeridaException e, HttpServletRequest request) {
    return problema(
        HttpStatus.BAD_REQUEST, "Clave externa requerida", "CLAVE_EXTERNA_REQUERIDA", e, request);
  }

  @ExceptionHandler(PacienteNoEncontradoException.class)
  public ProblemDetail noEncontrado(PacienteNoEncontradoException e, HttpServletRequest request) {
    return problema(
        HttpStatus.NOT_FOUND, "Paciente no encontrado", "PACIENTE_NO_ENCONTRADO", e, request);
  }

  @ExceptionHandler(DniDuplicadoException.class)
  public ProblemDetail dniDuplicado(DniDuplicadoException e, HttpServletRequest request) {
    ProblemDetail p = problema(HttpStatus.CONFLICT, "DNI duplicado", "DNI_DUPLICADO", e, request);
    p.setProperty("paciente_id", e.getPacienteId());
    p.setProperty("paciente_activo", e.isPacienteActivo());
    return p;
  }

  @ExceptionHandler(ConsentimientoNoConfiguradoException.class)
  public ProblemDetail consentimientoNoConfigurado(
      ConsentimientoNoConfiguradoException e, HttpServletRequest request) {
    return problema(
        HttpStatus.CONFLICT,
        "Consentimiento no configurado",
        "CONSENTIMIENTO_NO_CONFIGURADO",
        e,
        request);
  }

  private static ProblemDetail problema(
      HttpStatus estado, String titulo, String codigo, Exception e, HttpServletRequest request) {
    ProblemDetail p = ProblemDetail.forStatusAndDetail(estado, e.getMessage());
    p.setTitle(titulo);
    p.setProperty("codigo", codigo);
    p.setProperty("instance", request.getRequestURI());
    return p;
  }
}
