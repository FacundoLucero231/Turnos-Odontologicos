package com.globalodontologia.infrastructure.security;

import com.globalodontologia.domain.LimiteIntentosExcedidoException;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/**
 * Rate limiting de login por IP + email (design.md D4): ventana fija en memoria sobre un {@link
 * ConcurrentHashMap} con expiración por timestamp.
 *
 * <p><b>Por qué en memoria:</b> monolito single-instance (D4 descarta Bucket4j/Redis). Limitación
 * aceptada: el contador se pierde al reiniciar y no se comparte entre instancias — irrelevante con
 * una sola instancia en Docker Compose / bootRun local.
 *
 * <p><b>Ventana:</b> nace en el primer intento de la clave y vence al cumplirse {@code
 * app.auth.rate-limit.window-seconds}; al vencer, el siguiente intento vuelve a evaluar
 * credenciales (spec «Ventana expirada»). Cada intento —exitoso o fallido— cuenta.
 */
@Component
public class LoginRateLimiter {

  private final AuthProperties properties;

  private final ConcurrentHashMap<String, RegistroVentana> contadores = new ConcurrentHashMap<>();

  public LoginRateLimiter(AuthProperties properties) {
    this.properties = properties;
  }

  /**
   * Registra un intento de login para la combinación IP + email.
   *
   * @param ip dirección del cliente ({@code request.getRemoteAddr()})
   * @param email email intentado (aunque no exista: se cuenta igual)
   * @throws LimiteIntentosExcedidoException si el intento supera el máximo de la ventana vigente
   */
  public void registrarIntento(String ip, String email) {
    Instant ahora = Instant.now();
    long ventanaSegundos = properties.getRateLimit().getWindowSeconds();

    // Barrido de claves vencidas: sin esto, emails arbitrarios (no autenticados) crecerían el
    // mapa sin límite. Equivale a que la clave no existiera (la compute la recrearía igual).
    contadores.entrySet().removeIf(entry -> entry.getValue().vencida(ahora, ventanaSegundos));

    String clave = ip + "|" + email;
    RegistroVentana registro =
        contadores.compute(
            clave,
            (k, actual) ->
                actual == null
                    ? new RegistroVentana(ahora, 1)
                    : new RegistroVentana(actual.inicio(), actual.intentos() + 1));

    if (registro.intentos() > properties.getRateLimit().getMaxAttempts()) {
      throw new LimiteIntentosExcedidoException();
    }
  }

  /** Ventana fija: intentos acumulados desde el primero hasta vencer la ventana. */
  private record RegistroVentana(Instant inicio, int intentos) {

    boolean vencida(Instant ahora, long ventanaSegundos) {
      return ahora.isAfter(inicio.plusSeconds(ventanaSegundos));
    }
  }
}
