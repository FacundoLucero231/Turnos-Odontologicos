package com.globalodontologia.api;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.globalodontologia.application.BloqueoService.CrearBloqueo;

/** Cuerpo de {@code POST /api/bloqueos} (JSON {@code snake_case}, horas {@code HH:MM}). */
public record BloqueoRequest(
    @JsonProperty("profesional_id") Long profesionalId,
    String fecha,
    @JsonProperty("hora_inicio") String horaInicio,
    @JsonProperty("hora_fin") String horaFin,
    String motivo) {

  CrearBloqueo aEntrada() {
    return new CrearBloqueo(profesionalId, fecha, horaInicio, horaFin, motivo);
  }
}
