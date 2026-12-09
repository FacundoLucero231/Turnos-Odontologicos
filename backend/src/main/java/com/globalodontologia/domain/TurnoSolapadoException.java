package com.globalodontologia.domain;

/** El rango pedido se superpone con un turno activo del profesional (RN-01): 409. */
public class TurnoSolapadoException extends RuntimeException {

  private final transient TurnoRegistrado conflicto;

  public TurnoSolapadoException(TurnoRegistrado conflicto) {
    super("El horario se superpone con otro turno del profesional.");
    this.conflicto = conflicto;
  }

  /** Turno en disputa; puede ser {@code null} si lo detectó solo el índice único. */
  public TurnoRegistrado getConflicto() {
    return conflicto;
  }
}
