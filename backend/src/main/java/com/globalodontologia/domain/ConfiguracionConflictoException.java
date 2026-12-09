package com.globalodontologia.domain;

import java.util.List;

/**
 * Conflicto de negocio en la configuración (nombre de prestación duplicado, horario solapado). La
 * capa HTTP la convierte en 409 con el {@code codigo} indicado y, si hay, la propiedad {@code
 * conflicto} con los ids en disputa.
 */
public class ConfiguracionConflictoException extends RuntimeException {

  public static final String PRESTACION_DUPLICADA = "PRESTACION_DUPLICADA";
  public static final String HORARIO_SOLAPADO = "HORARIO_SOLAPADO";

  private final String codigo;
  private final List<Long> conflicto;

  public ConfiguracionConflictoException(String codigo, String mensaje, List<Long> conflicto) {
    super(mensaje);
    this.codigo = codigo;
    this.conflicto = List.copyOf(conflicto);
  }

  public String codigo() {
    return codigo;
  }

  public List<Long> conflicto() {
    return conflicto;
  }
}
