package com.globalodontologia.domain;

import java.time.LocalDate;
import java.time.LocalTime;

/** Bloqueo de agenda de un profesional: franja {@code [horaInicio, horaFin)} de una fecha. */
public record BloqueoAgenda(
    long id,
    long profesionalId,
    LocalDate fecha,
    LocalTime horaInicio,
    LocalTime horaFin,
    String motivo) {}
