package com.globalodontologia.domain;

import java.text.Normalizer;
import java.util.Locale;

/** Normalización de búsqueda (C-05 design D6): minúsculas y sin diacríticos. */
public final class TextoBusqueda {

  private TextoBusqueda() {}

  /** «Pérez» ⇒ «perez»; {@code null} ⇒ cadena vacía. */
  public static String normalizar(String texto) {
    if (texto == null) {
      return "";
    }
    String sinMarcas = Normalizer.normalize(texto, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
    return sinMarcas.trim().toLowerCase(Locale.ROOT);
  }

  /**
   * Si el término (sin puntos, espacios ni guiones) son solo dígitos, devuelve esos dígitos (se
   * trata como DNI, D3/D6); si no, {@code null}.
   */
  public static String comoDni(String termino) {
    if (termino == null) {
      return null;
    }
    String digitos = termino.replaceAll("[\\s.\\-]", "");
    return digitos.matches("\\d+") ? digitos : null;
  }
}
