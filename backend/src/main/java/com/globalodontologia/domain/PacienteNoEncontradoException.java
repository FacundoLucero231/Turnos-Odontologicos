package com.globalodontologia.domain;

/** El paciente solicitado no existe. */
public class PacienteNoEncontradoException extends RuntimeException {

  public PacienteNoEncontradoException(long id) {
    super("Paciente no encontrado: " + id);
  }
}
