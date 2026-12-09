package com.globalodontologia.api;

import com.globalodontologia.application.ParametroService;

/** Versión resultante de un cambio de parámetro. */
public record ParametroResponse(String clave, String valor, int version) {

  static ParametroResponse desde(ParametroService.Version v) {
    return new ParametroResponse(v.clave(), v.valor(), v.version());
  }
}
