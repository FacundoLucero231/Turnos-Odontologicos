package com.globalodontologia.infrastructure.security;

import java.util.Base64;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Claves de cifrado de datos personales (C-05 design D4): {@code app.datos.cifrado.clave} (Base64
 * de 32 bytes, AES-256) y {@code app.datos.cifrado.clave-hmac} (Base64 de ≥ 32 bytes). Llegan por
 * las variables de entorno {@code DATA_ENCRYPTION_KEY} / {@code DATA_HMAC_KEY} sin default; la
 * validación es <b>fail-fast</b>: sin clave o con longitud inválida el contexto no levanta.
 */
@ConfigurationProperties(prefix = "app.datos.cifrado")
public class DatosCifradoProperties implements InitializingBean {

  private static final int BYTES_REQUERIDOS = 32;

  /** Base64 de 32 bytes (AES-256-GCM). */
  private String clave;

  /** Base64 de al menos 32 bytes (HMAC-SHA256 del índice ciego). */
  private String claveHmac;

  public String getClave() {
    return clave;
  }

  public void setClave(String clave) {
    this.clave = clave;
  }

  public String getClaveHmac() {
    return claveHmac;
  }

  public void setClaveHmac(String claveHmac) {
    this.claveHmac = claveHmac;
  }

  public byte[] claveBytes() {
    return decodificar("app.datos.cifrado.clave (DATA_ENCRYPTION_KEY)", clave, true);
  }

  public byte[] claveHmacBytes() {
    return decodificar("app.datos.cifrado.clave-hmac (DATA_HMAC_KEY)", claveHmac, false);
  }

  @Override
  public void afterPropertiesSet() {
    claveBytes();
    claveHmacBytes();
  }

  private static byte[] decodificar(String propiedad, String valor, boolean exacta) {
    if (valor == null || valor.isBlank()) {
      throw new IllegalStateException(propiedad + " es obligatoria y no tiene valor por defecto");
    }
    byte[] bytes;
    try {
      bytes = Base64.getDecoder().decode(valor.trim());
    } catch (IllegalArgumentException e) {
      throw new IllegalStateException(propiedad + " debe estar codificada en Base64");
    }
    boolean valida = exacta ? bytes.length == BYTES_REQUERIDOS : bytes.length >= BYTES_REQUERIDOS;
    if (!valida) {
      throw new IllegalStateException(
          propiedad
              + " debe decodificar a "
              + (exacta ? "exactamente " : "al menos ")
              + BYTES_REQUERIDOS
              + " bytes");
    }
    return bytes;
  }
}
