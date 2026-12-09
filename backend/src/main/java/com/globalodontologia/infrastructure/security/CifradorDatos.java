package com.globalodontologia.infrastructure.security;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Cifrado de campos a nivel de aplicación (C-05 design D1/D3, Ley 25.326 / DD-06): AES-256-GCM con
 * IV aleatorio de 12 bytes por valor y tag de 128 bits, salida {@code v1:} + Base64(IV ‖
 * ciphertext). El prefijo de versión permite rotar claves sin migrar el formato. Además expone el
 * índice ciego HMAC-SHA256 (hex) usado para unicidad y búsqueda exacta por DNI.
 *
 * <p>Usa solo JCA del JDK. Reutilizable por C-15 (anamnesis). {@code null} se preserva en ambos
 * sentidos.
 */
public class CifradorDatos {

  /** Prefijo de versión de formato/clave. */
  public static final String PREFIJO_V1 = "v1:";

  private static final int LONGITUD_CLAVE = 32;
  private static final int LONGITUD_IV = 12;
  private static final int TAG_BITS = 128;

  private final SecretKeySpec claveCifrado;
  private final SecretKeySpec claveHmac;
  private final SecureRandom azar = new SecureRandom();

  public CifradorDatos(byte[] claveCifrado, byte[] claveHmac) {
    if (claveCifrado == null || claveCifrado.length != LONGITUD_CLAVE) {
      throw new IllegalArgumentException("La clave de cifrado debe tener 32 bytes (AES-256)");
    }
    if (claveHmac == null || claveHmac.length < LONGITUD_CLAVE) {
      throw new IllegalArgumentException("La clave HMAC debe tener al menos 32 bytes");
    }
    this.claveCifrado = new SecretKeySpec(claveCifrado, "AES");
    this.claveHmac = new SecretKeySpec(claveHmac, "HmacSHA256");
  }

  /** Cifra un texto; {@code null} ⇒ {@code null}. */
  public String cifrar(String claro) {
    if (claro == null) {
      return null;
    }
    try {
      byte[] iv = new byte[LONGITUD_IV];
      azar.nextBytes(iv);
      Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
      cipher.init(Cipher.ENCRYPT_MODE, claveCifrado, new GCMParameterSpec(TAG_BITS, iv));
      byte[] cifrado = cipher.doFinal(claro.getBytes(StandardCharsets.UTF_8));
      byte[] salida = new byte[iv.length + cifrado.length];
      System.arraycopy(iv, 0, salida, 0, iv.length);
      System.arraycopy(cifrado, 0, salida, iv.length, cifrado.length);
      return PREFIJO_V1 + Base64.getEncoder().encodeToString(salida);
    } catch (GeneralSecurityException e) {
      throw new CifradoDatosException("No se pudo cifrar el valor", e);
    }
  }

  /** Descifra un valor {@code v1:...}; {@code null} ⇒ {@code null}; sin prefijo ⇒ excepción. */
  public String descifrar(String cifrado) {
    if (cifrado == null) {
      return null;
    }
    if (!cifrado.startsWith(PREFIJO_V1)) {
      throw new CifradoDatosException(
          "El valor almacenado no tiene el prefijo de cifrado " + PREFIJO_V1);
    }
    try {
      byte[] datos = Base64.getDecoder().decode(cifrado.substring(PREFIJO_V1.length()));
      if (datos.length <= LONGITUD_IV) {
        throw new CifradoDatosException("Valor cifrado truncado");
      }
      Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
      cipher.init(
          Cipher.DECRYPT_MODE, claveCifrado, new GCMParameterSpec(TAG_BITS, datos, 0, LONGITUD_IV));
      byte[] claro = cipher.doFinal(datos, LONGITUD_IV, datos.length - LONGITUD_IV);
      return new String(claro, StandardCharsets.UTF_8);
    } catch (GeneralSecurityException | IllegalArgumentException e) {
      throw new CifradoDatosException(
          "No se pudo descifrar el valor (alterado o clave distinta)", e);
    }
  }

  /** HMAC-SHA256 en hex (64 caracteres) del valor: índice ciego determinístico. */
  public String hmac(String valor) {
    try {
      Mac mac = Mac.getInstance("HmacSHA256");
      mac.init(claveHmac);
      byte[] resultado = mac.doFinal(valor.getBytes(StandardCharsets.UTF_8));
      StringBuilder hex = new StringBuilder(resultado.length * 2);
      for (byte b : resultado) {
        hex.append(String.format("%02x", b));
      }
      return hex.toString();
    } catch (GeneralSecurityException e) {
      throw new CifradoDatosException("No se pudo calcular el HMAC", e);
    }
  }
}
