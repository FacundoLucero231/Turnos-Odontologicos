package com.globalodontologia.domain;

import java.util.List;

/** El request de turno no es válido (campos faltantes o mal formados): 400. */
public class DatosTurnoInvalidosException extends RuntimeException {

  private final List<String> campos;

  public DatosTurnoInvalidosException(List<String> campos) {
    super("Datos inválidos: " + String.join(", ", campos));
    this.campos = List.copyOf(campos);
  }

  public List<String> getCampos() {
    return campos;
  }
}
