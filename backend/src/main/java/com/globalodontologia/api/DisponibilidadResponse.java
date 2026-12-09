package com.globalodontologia.api;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.globalodontologia.application.TurnoService;
import com.globalodontologia.application.TurnoService.Disponibilidad;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

/** Huecos libres del día (JSON {@code snake_case}), horas en la zona del consultorio. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record DisponibilidadResponse(
    LocalDate fecha,
    @JsonProperty("profesional_id") long profesionalId,
    @JsonProperty("prestacion_id") Long prestacionId,
    @JsonProperty("duracion_min") Integer duracionMin,
    List<Hueco> huecos) {

  /** Rango libre {@code [inicio, fin)}. */
  public record Hueco(OffsetDateTime inicio, OffsetDateTime fin) {}

  static DisponibilidadResponse desde(Disponibilidad d) {
    return new DisponibilidadResponse(
        d.fecha(),
        d.profesionalId(),
        d.prestacionId(),
        d.duracionMin(),
        d.huecos().stream()
            .map(
                h ->
                    new Hueco(
                        h.inicio().atZone(TurnoService.ZONA).toOffsetDateTime(),
                        h.fin().atZone(TurnoService.ZONA).toOffsetDateTime()))
            .toList());
  }
}
