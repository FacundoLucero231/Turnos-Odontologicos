package com.globalodontologia.domain;

/** El alta no trae {@code clave_externa} (idempotencia obligatoria, RN-13 / DD-07). */
public class ClaveExternaRequeridaException extends RuntimeException {

  public ClaveExternaRequeridaException() {
    super("clave_externa es obligatoria para crear un paciente");
  }
}
