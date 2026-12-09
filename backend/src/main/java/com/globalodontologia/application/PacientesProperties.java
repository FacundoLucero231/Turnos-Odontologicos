package com.globalodontologia.application;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Parámetros operativos configurables de pacientes (regla dura 18, design D12): {@code
 * app.pacientes.busqueda.tamano-defecto} (20) y {@code tamano-maximo} (100).
 */
@Component
@ConfigurationProperties(prefix = "app.pacientes")
public class PacientesProperties {

  private Busqueda busqueda = new Busqueda();

  public Busqueda getBusqueda() {
    return busqueda;
  }

  public void setBusqueda(Busqueda busqueda) {
    this.busqueda = busqueda;
  }

  /** Paginación de la búsqueda. */
  public static class Busqueda {
    private int tamanoDefecto = 20;
    private int tamanoMaximo = 100;

    public int getTamanoDefecto() {
      return tamanoDefecto;
    }

    public void setTamanoDefecto(int tamanoDefecto) {
      this.tamanoDefecto = tamanoDefecto;
    }

    public int getTamanoMaximo() {
      return tamanoMaximo;
    }

    public void setTamanoMaximo(int tamanoMaximo) {
      this.tamanoMaximo = tamanoMaximo;
    }
  }
}
