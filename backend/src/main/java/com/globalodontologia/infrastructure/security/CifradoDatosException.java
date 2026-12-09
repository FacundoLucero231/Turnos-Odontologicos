package com.globalodontologia.infrastructure.security;

/**
 * Falla al cifrar/descifrar un dato personal (valor alterado, sin prefijo de versión o clave
 * incorrecta). Nunca incluye el valor en el mensaje (Ley 25.326, DD-06).
 */
public class CifradoDatosException extends RuntimeException {

  public CifradoDatosException(String mensaje) {
    super(mensaje);
  }

  public CifradoDatosException(String mensaje, Throwable causa) {
    super(mensaje, causa);
  }
}
