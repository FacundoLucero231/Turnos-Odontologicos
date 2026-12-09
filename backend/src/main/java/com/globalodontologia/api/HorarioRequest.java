package com.globalodontologia.api;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Cuerpo de {@code POST/PUT /api/horarios}. Horas como {@code HH:MM} y vigencias como {@code
 * AAAA-MM-DD} (texto: el servicio las valida y responde 400 con {@code CONFIGURACION_INVALIDA}).
 */
public record HorarioRequest(
    @JsonProperty("profesional_id") Long profesionalId,
    @JsonProperty("dia_semana") Integer diaSemana,
    @JsonProperty("hora_inicio") String horaInicio,
    @JsonProperty("hora_fin") String horaFin,
    @JsonProperty("vigente_desde") String vigenteDesde,
    @JsonProperty("vigente_hasta") String vigenteHasta) {}
