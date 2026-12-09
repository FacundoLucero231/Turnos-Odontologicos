package com.globalodontologia.domain;

/** No hay texto de consentimiento vigente cargado: no se puede otorgar consentimiento. */
public class ConsentimientoNoConfiguradoException extends RuntimeException {

  public ConsentimientoNoConfiguradoException() {
    super("No hay un texto de consentimiento vigente configurado");
  }
}
