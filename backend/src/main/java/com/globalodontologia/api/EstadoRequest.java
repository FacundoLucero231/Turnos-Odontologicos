package com.globalodontologia.api;

/**
 * Cuerpo de {@code PATCH /api/turnos/{id}/estado}: el estado destino (enum {@code estado_turno}).
 */
public record EstadoRequest(String estado) {}
