package com.globalodontologia.domain;

/** Paciente, profesional o prestación inexistente al crear un turno: 404 con código propio. */
public class ReferenciaTurnoNoEncontradaException extends RuntimeException {

  private final String codigo;

  public ReferenciaTurnoNoEncontradaException(String codigo, String mensaje) {
    super(mensaje);
    this.codigo = codigo;
  }

  public String getCodigo() {
    return codigo;
  }
}
