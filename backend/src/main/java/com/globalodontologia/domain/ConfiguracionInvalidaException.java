package com.globalodontologia.domain;

/**
 * Dato de configuración inválido (duración no positiva, rango horario inválido, valor de parámetro
 * con formato incorrecto…). La capa HTTP la convierte en 400 {@code CONFIGURACION_INVALIDA}.
 */
public class ConfiguracionInvalidaException extends RuntimeException {

  public ConfiguracionInvalidaException(String mensaje) {
    super(mensaje);
  }
}
