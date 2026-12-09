package com.globalodontologia.domain;

import java.util.List;

/** Página de resultados; {@code pagina} cuenta desde 0. */
public record Pagina<T>(List<T> contenido, int pagina, int tamano, long total) {}
