package com.globalodontologia.api;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.globalodontologia.domain.BloqueoAgenda;

/** Bloqueo de agenda (JSON {@code snake_case}; horas {@code HH:MM}, fecha ISO). */
public record BloqueoResponse(
    long id,
    @JsonProperty("profesional_id") long profesionalId,
    String fecha,
    @JsonProperty("hora_inicio") String horaInicio,
    @JsonProperty("hora_fin") String horaFin,
    String motivo) {

  static BloqueoResponse desde(BloqueoAgenda b) {
    return new BloqueoResponse(
        b.id(),
        b.profesionalId(),
        b.fecha().toString(),
        b.horaInicio().toString(),
        b.horaFin().toString(),
        b.motivo());
  }
}
