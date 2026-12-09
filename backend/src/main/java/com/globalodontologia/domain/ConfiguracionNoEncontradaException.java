package com.globalodontologia.domain;

/**
 * Recurso de configuración inexistente (prestación, horario, profesional o clave de parámetro fuera
 * del catálogo). La capa HTTP la convierte en 404 {@code CONFIGURACION_NO_ENCONTRADA}.
 */
public class ConfiguracionNoEncontradaException extends RuntimeException {

  public ConfiguracionNoEncontradaException(String mensaje) {
    super(mensaje);
  }
}
