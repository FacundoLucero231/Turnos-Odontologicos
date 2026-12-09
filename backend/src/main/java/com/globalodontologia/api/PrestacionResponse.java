package com.globalodontologia.api;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.globalodontologia.domain.Prestacion;
import java.math.BigDecimal;

/** Representación JSON de una {@link Prestacion}. */
public record PrestacionResponse(
    @JsonProperty("id") long id,
    @JsonProperty("nombre") String nombre,
    @JsonProperty("duracion_min") int duracionMin,
    @JsonProperty("precio") BigDecimal precio,
    @JsonProperty("requiere_presupuesto") boolean requierePresupuesto,
    @JsonProperty("activa") boolean activa) {

  static PrestacionResponse desde(Prestacion p) {
    return new PrestacionResponse(
        p.id(), p.nombre(), p.duracionMin(), p.precio(), p.requierePresupuesto(), p.activa());
  }
}
