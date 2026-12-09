package com.globalodontologia.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Tabla de transiciones del turno (C-10 task 5.1, design D6 / RN-08). */
class TransicionesTurnoTest {

  private static final List<String> ESTADOS =
      List.of("RESERVADO", "CONFIRMADO", "ATENDIDO", "AUSENTE", "CANCELADO");

  @Test
  void aristasValidasDesdeReservado() {
    assertThat(TransicionesTurno.permitida("RESERVADO", "CONFIRMADO")).isTrue();
    assertThat(TransicionesTurno.permitida("RESERVADO", "CANCELADO")).isTrue();
    assertThat(TransicionesTurno.permitida("RESERVADO", "AUSENTE")).isTrue();
  }

  @Test
  void aristasValidasDesdeConfirmado() {
    assertThat(TransicionesTurno.permitida("CONFIRMADO", "ATENDIDO")).isTrue();
    assertThat(TransicionesTurno.permitida("CONFIRMADO", "CANCELADO")).isTrue();
    assertThat(TransicionesTurno.permitida("CONFIRMADO", "AUSENTE")).isTrue();
    assertThat(TransicionesTurno.permitida("CONFIRMADO", "RESERVADO")).isTrue();
  }

  @Test
  void ausentePuedeRecuperarseAReservado() {
    assertThat(TransicionesTurno.permitida("AUSENTE", "RESERVADO")).isTrue();
    assertThat(TransicionesTurno.permitida("AUSENTE", "ATENDIDO")).isFalse();
  }

  @Test
  void saltoDirectoReservadoAAtendidoEsInvalido() {
    assertThat(TransicionesTurno.permitida("RESERVADO", "ATENDIDO")).isFalse();
  }

  @Test
  void terminalesNoTienenSalida() {
    for (String destino : ESTADOS) {
      assertThat(TransicionesTurno.permitida("ATENDIDO", destino)).isFalse();
      assertThat(TransicionesTurno.permitida("CANCELADO", destino)).isFalse();
    }
    assertThat(TransicionesTurno.destinos("ATENDIDO")).isEmpty();
    assertThat(TransicionesTurno.destinos("CANCELADO")).isEmpty();
  }

  @Test
  void mismoEstadoNoEsUnaTransicion() {
    for (String e : ESTADOS) {
      assertThat(TransicionesTurno.permitida(e, e)).isFalse();
    }
  }

  @Test
  void soloExistenLosCincoEstadosDelEnum() {
    assertThat(TransicionesTurno.esEstadoValido("REPROGRAMADO")).isFalse();
    assertThat(TransicionesTurno.esEstadoValido(null)).isFalse();
    assertThat(TransicionesTurno.esEstadoValido("confirmado")).isFalse();
    for (String e : ESTADOS) {
      assertThat(TransicionesTurno.esEstadoValido(e)).isTrue();
    }
  }

  @Test
  void destinosDeReservadoSonExactamenteTres() {
    assertThat(TransicionesTurno.destinos("RESERVADO"))
        .isEqualTo(Set.of("CONFIRMADO", "CANCELADO", "AUSENTE"));
  }

  @Test
  void soloReservadoYConfirmadoSonActivos() {
    assertThat(TransicionesTurno.esActivo("RESERVADO")).isTrue();
    assertThat(TransicionesTurno.esActivo("CONFIRMADO")).isTrue();
    assertThat(TransicionesTurno.esActivo("AUSENTE")).isFalse();
    assertThat(TransicionesTurno.esActivo("CANCELADO")).isFalse();
    assertThat(TransicionesTurno.esActivo("ATENDIDO")).isFalse();
  }
}
