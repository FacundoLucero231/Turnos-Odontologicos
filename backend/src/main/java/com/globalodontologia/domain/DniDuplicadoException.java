package com.globalodontologia.domain;

/** El DNI ya pertenece a otro paciente (activo o dado de baja). */
public class DniDuplicadoException extends RuntimeException {

  private final long pacienteId;
  private final boolean pacienteActivo;

  public DniDuplicadoException(long pacienteId, boolean pacienteActivo) {
    super("Ya existe un paciente con ese DNI");
    this.pacienteId = pacienteId;
    this.pacienteActivo = pacienteActivo;
  }

  public long getPacienteId() {
    return pacienteId;
  }

  public boolean isPacienteActivo() {
    return pacienteActivo;
  }
}
