package com.globalodontologia.domain;

import java.util.List;

/** Datos de paciente inválidos; expone solo los nombres de campo, nunca los valores. */
public class DatosPacienteInvalidosException extends RuntimeException {

  private final List<String> campos;

  public DatosPacienteInvalidosException(List<String> campos) {
    super("Datos de paciente inválidos: " + String.join(", ", campos));
    this.campos = List.copyOf(campos);
  }

  public List<String> getCampos() {
    return campos;
  }
}
