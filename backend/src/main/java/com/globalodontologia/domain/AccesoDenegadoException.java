package com.globalodontologia.domain;

/** El rol de la sesión no alcanza para la operación (estrechamiento a ADMIN, C-10 D2): 403. */
public class AccesoDenegadoException extends RuntimeException {

  public AccesoDenegadoException(String mensaje) {
    super(mensaje);
  }
}
