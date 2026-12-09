package com.globalodontologia.domain;

/**
 * Regla de negocio que impide crear el turno (409): {@code PRESTACION_INACTIVA}, {@code
 * PACIENTE_INACTIVO}, {@code FUERA_DE_HORARIO}, {@code TURNO_EN_BLOQUEO}.
 */
public class TurnoRechazadoException extends RuntimeException {

  private final String codigo;

  public TurnoRechazadoException(String codigo, String mensaje) {
    super(mensaje);
    this.codigo = codigo;
  }

  public String getCodigo() {
    return codigo;
  }
}
