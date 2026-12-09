package com.globalodontologia.domain;

import java.time.LocalDate;
import java.time.LocalTime;

/**
 * Lógica pura de solapamiento de horarios (design D4, RN-06): las horas son el semidominio {@code
 * [inicio, fin)} (los contiguos no solapan) y las vigencias son intervalos inclusivos de fecha con
 * {@code null} como extremo abierto.
 */
public final class HorarioSolapamiento {

  private HorarioSolapamiento() {}

  /** {@code a.inicio < b.fin && b.inicio < a.fin}. */
  public static boolean horasSolapan(
      LocalTime inicioA, LocalTime finA, LocalTime inicioB, LocalTime finB) {
    return inicioA.isBefore(finB) && inicioB.isBefore(finA);
  }

  /** No solapan si {@code a.hasta < b.desde} o {@code b.hasta < a.desde} (null = infinito). */
  public static boolean vigenciasSolapan(
      LocalDate desdeA, LocalDate hastaA, LocalDate desdeB, LocalDate hastaB) {
    boolean aTerminaAntes = hastaA != null && desdeB != null && hastaA.isBefore(desdeB);
    boolean bTerminaAntes = hastaB != null && desdeA != null && hastaB.isBefore(desdeA);
    return !(aTerminaAntes || bTerminaAntes);
  }
}
