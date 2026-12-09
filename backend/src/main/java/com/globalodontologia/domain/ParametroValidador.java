package com.globalodontologia.domain;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/**
 * Catálogo cerrado de parámetros operativos escribibles y su validador por clave (design D5): una
 * sola tabla declarativa {@code clave → predicado}. {@code consentimiento.ley_25326} queda fuera a
 * propósito (texto legal versionado, C-15).
 */
public final class ParametroValidador {

  private static final Pattern HORA_HHMM = Pattern.compile("([01][0-9]|2[0-3]):[0-5][0-9]");
  private static final Pattern ENTERO_NO_NEGATIVO = Pattern.compile("[0-9]{1,9}");

  private static final Predicate<String> ENTERO = v -> ENTERO_NO_NEGATIVO.matcher(v).matches();
  private static final Predicate<String> HORA = v -> HORA_HHMM.matcher(v).matches();

  private static final Map<String, Predicate<String>> CATALOGO = catalogo();

  private ParametroValidador() {}

  private static Map<String, Predicate<String>> catalogo() {
    Map<String, Predicate<String>> tabla = new LinkedHashMap<>();
    tabla.put("agenda.anticipacion_minima_horas", ENTERO);
    tabla.put("agenda.ventana_cancelacion_horas", ENTERO);
    tabla.put("agenda.tolerancia_gracia_minutos", ENTERO);
    tabla.put("agenda.cierre_caja_hora", HORA);
    tabla.put("recordatorio.primer_aviso_horas", ENTERO);
    tabla.put("recordatorio.segundo_aviso_horas", ENTERO);
    return Map.copyOf(tabla);
  }

  /** Claves del catálogo operativo. */
  public static Set<String> claves() {
    return CATALOGO.keySet();
  }

  /**
   * Valida clave y valor.
   *
   * @throws ConfiguracionNoEncontradaException si la clave no pertenece al catálogo
   * @throws ConfiguracionInvalidaException si el valor no cumple el formato de la clave
   */
  public static void validar(String clave, String valor) {
    Predicate<String> predicado = CATALOGO.get(clave);
    if (predicado == null) {
      throw new ConfiguracionNoEncontradaException("Parámetro desconocido: " + clave);
    }
    if (valor == null || !predicado.test(valor)) {
      String esperado =
          predicado == HORA ? "una hora HH:MM (00:00-23:59)" : "un entero no negativo";
      throw new ConfiguracionInvalidaException(
          "Valor inválido para " + clave + ": se esperaba " + esperado + ".");
    }
  }
}
