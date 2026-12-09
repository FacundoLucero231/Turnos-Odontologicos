package com.globalodontologia.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Lógica pura de rangos (C-10 task 3.1, design D3/D9). */
class IntervaloTest {

  private static final Instant T0 = Instant.parse("2026-12-14T12:00:00Z");

  private static Instant min(int m) {
    return T0.plusSeconds(m * 60L);
  }

  private static Intervalo i(int desde, int hasta) {
    return new Intervalo(min(desde), min(hasta));
  }

  @Test
  void solapamientoParcialYContenidoSolapan() {
    assertThat(i(0, 30).solapa(i(15, 45))).isTrue();
    assertThat(i(0, 60).solapa(i(10, 20))).isTrue();
    assertThat(i(10, 20).solapa(i(0, 60))).isTrue();
  }

  @Test
  void contiguosYDisjuntosNoSolapan() {
    assertThat(i(0, 30).solapa(i(30, 60))).isFalse();
    assertThat(i(30, 60).solapa(i(0, 30))).isFalse();
    assertThat(i(0, 30).solapa(i(45, 60))).isFalse();
  }

  @Test
  void finNuloEsConservadorYOcupaDesdeSuInicio() {
    assertThat(Intervalo.solapaConservador(i(10, 40), min(20), null)).isTrue();
    assertThat(Intervalo.solapaConservador(i(10, 40), min(40), null)).isFalse();
    assertThat(Intervalo.solapaConservador(i(10, 40), min(0), min(10))).isFalse();
    assertThat(Intervalo.solapaConservador(i(10, 40), min(0), min(11))).isTrue();
  }

  @Test
  void intervaloInvertidoEsInvalido() {
    assertThatThrownBy(() -> i(30, 30)).isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void restarDejaLosHuecosEntreOcupados() {
    List<Intervalo> libres = Intervalo.restar(List.of(i(0, 240)), List.of(i(60, 90), i(120, 150)));
    assertThat(libres).containsExactly(i(0, 60), i(90, 120), i(150, 240));
  }

  @Test
  void restarSinOcupadosDevuelveLaBaseYOcupadoQueCubreTodoNoDejaNada() {
    assertThat(Intervalo.restar(List.of(i(0, 100)), List.of())).containsExactly(i(0, 100));
    assertThat(Intervalo.restar(List.of(i(0, 100)), List.of(i(-10, 200)))).isEmpty();
  }

  @Test
  void restarRespetaLosBordesDeLaBaseYOcupadosEncimados() {
    assertThat(Intervalo.restar(List.of(i(0, 100)), List.of(i(-20, 10), i(5, 30), i(90, 120))))
        .containsExactly(i(30, 90));
  }

  @Test
  void troceoUsaLaDuracionDadaYDescartaElResto() {
    List<Intervalo> slots = Intervalo.trocear(List.of(i(0, 100)), Duration.ofMinutes(30));
    assertThat(slots).containsExactly(i(0, 30), i(30, 60), i(60, 90));
    assertThat(Intervalo.trocear(List.of(i(0, 20)), Duration.ofMinutes(30))).isEmpty();
    assertThat(Intervalo.trocear(List.of(i(0, 45)), Duration.ofMinutes(15))).hasSize(3);
  }
}
