package com.globalodontologia.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.security.SecureRandom;
import org.junit.jupiter.api.Test;

/**
 * Tarea 3.1 (design D1/D3): cifrado AES-256-GCM a nivel de aplicación e índice ciego HMAC-SHA256.
 */
class CifradorDatosTest {

  private static byte[] clave(int semilla) {
    byte[] bytes = new byte[32];
    for (int i = 0; i < bytes.length; i++) {
      bytes[i] = (byte) (semilla + i);
    }
    return bytes;
  }

  private final CifradorDatos cifrador = new CifradorDatos(clave(1), clave(100));

  @Test
  void idaYVueltaDevuelveElTextoOriginal() {
    assertThat(cifrador.descifrar(cifrador.cifrar("30123456"))).isEqualTo("30123456");
    assertThat(cifrador.descifrar(cifrador.cifrar("ñandú +54 9 11 5555-1234 ✓")))
        .isEqualTo("ñandú +54 9 11 5555-1234 ✓");
  }

  @Test
  void dosCifradosDelMismoValorDifierenPorIvAleatorio() {
    String a = cifrador.cifrar("juan@example.com");
    String b = cifrador.cifrar("juan@example.com");
    assertThat(a).isNotEqualTo(b);
    assertThat(cifrador.descifrar(a)).isEqualTo(cifrador.descifrar(b));
  }

  @Test
  void laSalidaLlevaPrefijoDeVersionYNoContieneElValorEnClaro() {
    String cifrado = cifrador.cifrar("30123456");
    assertThat(cifrado).startsWith("v1:").doesNotContain("30123456");
  }

  @Test
  void ciphertextAlteradoLanzaExcepcion() {
    String cifrado = cifrador.cifrar("30123456");
    int ultimo = cifrado.length() - 5;
    char original = cifrado.charAt(ultimo);
    char otro = original == 'A' ? 'B' : 'A';
    String alterado = cifrado.substring(0, ultimo) + otro + cifrado.substring(ultimo + 1);
    assertThatThrownBy(() -> cifrador.descifrar(alterado))
        .isInstanceOf(CifradoDatosException.class);
  }

  @Test
  void descifrarConOtraClaveLanzaExcepcion() {
    String cifrado = cifrador.cifrar("30123456");
    CifradorDatos otro = new CifradorDatos(clave(50), clave(100));
    assertThatThrownBy(() -> otro.descifrar(cifrado)).isInstanceOf(CifradoDatosException.class);
  }

  @Test
  void valorSinPrefijoLanzaExcepcionExplicita() {
    assertThatThrownBy(() -> cifrador.descifrar("30123456"))
        .isInstanceOf(CifradoDatosException.class)
        .hasMessageContaining("v1:");
  }

  @Test
  void nuloDevuelveNuloEnAmbosSentidos() {
    assertThat(cifrador.cifrar(null)).isNull();
    assertThat(cifrador.descifrar(null)).isNull();
  }

  @Test
  void hmacEsDeterministicoParaElMismoValor() {
    assertThat(cifrador.hmac("30123456")).isEqualTo(cifrador.hmac("30123456"));
    assertThat(cifrador.hmac("30123456")).matches("[0-9a-f]{64}");
  }

  @Test
  void hmacDifiereConOtroValorOConOtraClave() {
    assertThat(cifrador.hmac("30123456")).isNotEqualTo(cifrador.hmac("30123457"));
    CifradorDatos otraClave = new CifradorDatos(clave(1), clave(77));
    assertThat(otraClave.hmac("30123456")).isNotEqualTo(cifrador.hmac("30123456"));
  }

  @Test
  void claveDeCifradoDeLongitudInvalidaSeRechaza() {
    byte[] corta = new byte[16];
    new SecureRandom().nextBytes(corta);
    assertThatThrownBy(() -> new CifradorDatos(corta, clave(100)))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
