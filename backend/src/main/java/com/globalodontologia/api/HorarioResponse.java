package com.globalodontologia.api;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.globalodontologia.domain.HorarioProfesional;

/** Representación JSON de un {@link HorarioProfesional} (horas {@code HH:MM}, fechas ISO). */
public record HorarioResponse(
    @JsonProperty("id") long id,
    @JsonProperty("profesional_id") long profesionalId,
    @JsonProperty("dia_semana") int diaSemana,
    @JsonProperty("hora_inicio") String horaInicio,
    @JsonProperty("hora_fin") String horaFin,
    @JsonProperty("vigente_desde") String vigenteDesde,
    @JsonProperty("vigente_hasta") String vigenteHasta) {

  static HorarioResponse desde(HorarioProfesional h) {
    return new HorarioResponse(
        h.id(),
        h.profesionalId(),
        h.diaSemana(),
        h.horaInicio().toString(),
        h.horaFin().toString(),
        h.vigenteDesde() == null ? null : h.vigenteDesde().toString(),
        h.vigenteHasta() == null ? null : h.vigenteHasta().toString());
  }
}
