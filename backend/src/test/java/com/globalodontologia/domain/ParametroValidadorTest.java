package com.globalodontologia.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

/** Tarea 4.1 (design D5): catálogo cerrado de claves y validador por tipo. */
class ParametroValidadorTest {

  @Test
  void catalogoTieneLasSeisClavesOperativasYNoElConsentimiento() {
    assertThat(ParametroValidador.claves())
        .containsExactlyInAnyOrder(
            "agenda.anticipacion_minima_horas",
            "agenda.ventana_cancelacion_horas",
            "agenda.tolerancia_gracia_minutos",
            "agenda.cierre_caja_hora",
            "recordatorio.primer_aviso_horas",
            "recordatorio.segundo_aviso_horas");
  }

  @Test
  void enterosNoNegativosSeAceptan() {
    ParametroValidador.validar("agenda.anticipacion_minima_horas", "0");
    ParametroValidador.validar("agenda.tolerancia_gracia_minutos", "15");
    ParametroValidador.validar("recordatorio.primer_aviso_horas", "48");
  }

  @Test
  void enterosInvalidosSeRechazan() {
    for (String malo : new String[] {"-1", "abc", "", " ", "1.5", "2 horas", "99999999999"}) {
      assertThatThrownBy(() -> ParametroValidador.validar("agenda.anticipacion_minima_horas", malo))
          .as(malo)
          .isInstanceOf(ConfiguracionInvalidaException.class);
    }
    assertThatThrownBy(() -> ParametroValidador.validar("agenda.anticipacion_minima_horas", null))
        .isInstanceOf(ConfiguracionInvalidaException.class);
  }

  @Test
  void horaHHMMValidaSeAcepta() {
    ParametroValidador.validar("agenda.cierre_caja_hora", "00:00");
    ParametroValidador.validar("agenda.cierre_caja_hora", "18:00");
    ParametroValidador.validar("agenda.cierre_caja_hora", "23:59");
  }

  @Test
  void horaInvalidaSeRechaza() {
    for (String mala :
        new String[] {"25:00", "24:00", "12:60", "9:00", "18", "18:00:00", "ab:cd"}) {
      assertThatThrownBy(() -> ParametroValidador.validar("agenda.cierre_caja_hora", mala))
          .as(mala)
          .isInstanceOf(ConfiguracionInvalidaException.class);
    }
  }

  @Test
  void claveFueraDelCatalogoEsNoEncontrada() {
    assertThatThrownBy(() -> ParametroValidador.validar("agenda.inexistente", "1"))
        .isInstanceOf(ConfiguracionNoEncontradaException.class);
    assertThatThrownBy(() -> ParametroValidador.validar("consentimiento.ley_25326", "texto"))
        .isInstanceOf(ConfiguracionNoEncontradaException.class);
  }
}
