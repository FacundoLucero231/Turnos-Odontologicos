package com.globalodontologia.domain;

/** Profesional activo visible en la agenda (lectura bajo el recurso TURNO). */
public record ProfesionalAgenda(long id, String nombre, String especialidad, String matricula) {}
