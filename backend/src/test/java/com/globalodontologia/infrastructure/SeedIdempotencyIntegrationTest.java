package com.globalodontologia.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/**
 * Spec initial-seed-data — Seed idempotente: re-ejecutar el contenido de {@code V002__seed.sql}
 * sobre la misma base no cambia ningún conteo de filas sembradas (design.md decisión 1: {@code ON
 * CONFLICT DO NOTHING} con constraints únicos con nombre).
 */
@SpringBootTest
@Transactional
class SeedIdempotencyIntegrationTest {

  /** Tablas con datos sembrados por V002 (+ paciente, que el seed no toca pero se vigila). */
  private static final String[] TABLAS_VIGILADAS = {
    "usuario",
    "profesional",
    "horario_profesional",
    "prestacion",
    "parametro",
    "paciente",
    "turno",
    "recordatorio",
    "auditoria_log",
    "ficha_clinica",
    "odontograma_estado",
    "evolucion",
    "bloqueo_agenda"
  };

  @Autowired private DataSource dataSource;

  private DatabaseTestSupport db;

  @BeforeEach
  void preparar() {
    db = new DatabaseTestSupport(dataSource);
  }

  @AfterEach
  void liberar() {
    db.close();
  }

  /** Escenario "Re-ejecución del seed": ningún conteo de filas sembradas cambia. */
  @Test
  void reEjecutarElSeedNoCambiaNingunConteo() throws SQLException, IOException {
    Map<String, Long> antes = contarFilasDeTodasLasTablas();

    db.ejecutarScript(leerV002());

    Map<String, Long> despues = contarFilasDeTodasLasTablas();
    assertThat(despues)
        .as("la segunda ejecución de V002 no duplica ni elimina filas en ninguna tabla")
        .isEqualTo(antes);
    // Sanity: las tablas sembradas realmente tienen filas (si no, la igualdad sería vacía)
    assertThat(antes.get("usuario")).isGreaterThanOrEqualTo(1);
    assertThat(antes.get("prestacion")).isEqualTo(6);
    assertThat(
            db.contar(
                "SELECT count(*) FROM horario_profesional h"
                    + " JOIN profesional p ON p.id = h.profesional_id"
                    + " JOIN usuario u ON u.id = p.usuario_id"
                    + " WHERE u.email = 'admin@consultorio.local'"))
        .as("6 horarios del profesional sembrado (otros profesionales de dev no cuentan)")
        .isEqualTo(6);
    assertThat(antes.get("parametro")).isGreaterThanOrEqualTo(7);
  }

  /**
   * Control positivo: demuestra que la medición de conteos detecta duplicados reales (la aserción
   * de idempotencia no es tautológica). Se revierte con la transacción del test.
   */
  @Test
  void elConteoDetectaFilasNuevas() throws SQLException {
    Map<String, Long> antes = contarFilasDeTodasLasTablas();

    db.ejecutar(
        "INSERT INTO prestacion (nombre, duracion_min, precio)"
            + " VALUES ('Prueba de conteo', 10, 100.00)");

    Map<String, Long> despues = contarFilasDeTodasLasTablas();
    assertThat(despues).isNotEqualTo(antes);
    assertThat(despues.get("prestacion")).isEqualTo(antes.get("prestacion") + 1);
  }

  private Map<String, Long> contarFilasDeTodasLasTablas() throws SQLException {
    Map<String, Long> conteos = new LinkedHashMap<>();
    for (String tabla : TABLAS_VIGILADAS) {
      conteos.put(tabla, db.contar("SELECT count(*) FROM " + tabla));
    }
    return conteos;
  }

  private String leerV002() throws IOException {
    try (InputStream flujo = getClass().getResourceAsStream("/db/migration/V002__seed.sql")) {
      if (flujo == null) {
        throw new IOException("No se encontró /db/migration/V002__seed.sql en el classpath");
      }
      return new String(flujo.readAllBytes(), StandardCharsets.UTF_8);
    }
  }
}
