package com.globalodontologia.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.LocalTime;
import org.junit.jupiter.api.Test;

/**
 * Tarea 3.1 (design D4.1/D4.2): solapamiento de horas [inicio, fin) y de vigencia con NULL abierto.
 */
class HorarioSolapamientoTest {

  private static LocalTime t(String hhmm) {
    return LocalTime.parse(hhmm);
  }

  private static LocalDate d(String iso) {
    return LocalDate.parse(iso);
  }

  private static boolean horas(String ai, String af, String bi, String bf) {
    return HorarioSolapamiento.horasSolapan(t(ai), t(af), t(bi), t(bf));
  }

  @Test
  void horasParcialmenteSuperpuestasSolapan() {
    assertThat(horas("09:00", "12:00", "10:00", "14:00")).isTrue();
    assertThat(horas("10:00", "14:00", "09:00", "12:00")).isTrue();
  }

  @Test
  void horasContenidasYDuplicadasSolapan() {
    assertThat(horas("09:00", "18:00", "10:00", "11:00")).isTrue();
    assertThat(horas("09:00", "12:00", "09:00", "12:00")).isTrue();
  }

  @Test
  void horasContiguasNoSolapan() {
    assertThat(horas("09:00", "12:00", "12:00", "14:00")).isFalse();
    assertThat(horas("12:00", "14:00", "09:00", "12:00")).isFalse();
  }

  @Test
  void horasDisjuntasNoSolapan() {
    assertThat(horas("09:00", "10:00", "11:00", "12:00")).isFalse();
  }

  @Test
  void vigenciaAbiertaSolapaConCualquiera() {
    assertThat(HorarioSolapamiento.vigenciasSolapan(null, null, d("2027-01-01"), d("2027-01-31")))
        .isTrue();
    assertThat(HorarioSolapamiento.vigenciasSolapan(null, null, null, null)).isTrue();
  }

  @Test
  void vigenciasConExtremoCompartidoSolapanPorSerInclusivas() {
    assertThat(
            HorarioSolapamiento.vigenciasSolapan(
                d("2027-01-01"), d("2027-01-31"), d("2027-01-31"), d("2027-02-28")))
        .isTrue();
  }

  @Test
  void vigenciasDisjuntasNoSolapan() {
    assertThat(
            HorarioSolapamiento.vigenciasSolapan(
                d("2027-01-01"), d("2027-01-31"), d("2027-02-01"), null))
        .isFalse();
    assertThat(HorarioSolapamiento.vigenciasSolapan(d("2027-02-01"), null, null, d("2027-01-31")))
        .isFalse();
  }

  @Test
  void vigenciaConUnSoloExtremoAbiertoSeComportaComoInfinito() {
    assertThat(HorarioSolapamiento.vigenciasSolapan(null, d("2027-01-31"), d("2027-01-15"), null))
        .isTrue();
    assertThat(
            HorarioSolapamiento.vigenciasSolapan(
                d("2027-03-01"), null, d("2027-01-01"), d("2027-02-28")))
        .isFalse();
  }
}
