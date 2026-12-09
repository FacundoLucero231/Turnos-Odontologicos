package com.globalodontologia.domain;

import java.time.LocalDate;
import java.time.LocalTime;

/** Horario semanal de un profesional con vigencia opcional (tabla {@code horario_profesional}). */
public record HorarioProfesional(
    long id,
    long profesionalId,
    int diaSemana,
    LocalTime horaInicio,
    LocalTime horaFin,
    LocalDate vigenteDesde,
    LocalDate vigenteHasta) {}
