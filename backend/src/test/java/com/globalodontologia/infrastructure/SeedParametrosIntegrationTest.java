package com.globalodontologia.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.SQLException;
import java.util.List;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/**
 * Spec initial-seed-data — Parámetros de agenda configurables (RN-05, RN-14, «Configurable >
 * hardcodeado», PQ-07) y texto de consentimiento de la Ley 25.326 versionado (RN-23), en la tabla
 * {@code parametro} (design.md decisión 3: modificables por el admin sin redeploy).
 */
@SpringBootTest
@Transactional
class SeedParametrosIntegrationTest {

  private static final List<String> PARAMETROS_DE_AGENDA =
      List.of(
          "agenda.anticipacion_minima_horas",
          "agenda.ventana_cancelacion_horas",
          "agenda.tolerancia_gracia_minutos",
          "agenda.cierre_caja_hora",
          "recordatorio.primer_aviso_horas",
          "recordatorio.segundo_aviso_horas");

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

  /** Escenario "Parámetros con valor por defecto": los 6 parámetros de agenda existen. */
  @Test
  void parametrosDeAgendaExistenConValorPorDefecto() throws SQLException {
    for (String clave : PARAMETROS_DE_AGENDA) {
      long encontrados =
          db.contar(
              "SELECT count(*) FROM parametro"
                  + " WHERE clave = ? AND version >= 1 AND vigente = TRUE"
                  + " AND valor IS NOT NULL AND length(trim(valor)) > 0",
              clave);
      assertThat(encontrados)
          .as("el parámetro %s existe con valor por defecto vigente", clave)
          .isEqualTo(1);
    }
  }

  /** Escenario modificación sin redeploy: el admin puede cambiar un valor (RN-05 / PQ-07). */
  @Test
  void parametroModificableSinRedeploy() throws SQLException {
    String clave = "agenda.anticipacion_minima_horas";
    String original = db.texto("SELECT valor FROM parametro WHERE clave = ?", clave);

    int filas =
        db.ejecutar(
            "UPDATE parametro SET valor = ?, actualizado_en = now() WHERE clave = ? AND vigente",
            "48",
            clave);
    String modificado = db.texto("SELECT valor FROM parametro WHERE clave = ?", clave);

    assertThat(filas).isEqualTo(1);
    assertThat(original).isNotEqualTo(modificado);
    assertThat(modificado).isEqualTo("48");

    db.ejecutar("UPDATE parametro SET valor = ? WHERE clave = ? AND vigente", original, clave);
    assertThat(db.texto("SELECT valor FROM parametro WHERE clave = ?", clave)).isEqualTo(original);
  }

  /** Escenario "Consentimiento vigente disponible": versión activa del texto Ley 25.326. */
  @Test
  void consentimientoLey25326Vigente() throws SQLException {
    long vigentes =
        db.contar(
            "SELECT count(*) FROM parametro"
                + " WHERE clave = 'consentimiento.ley_25326'"
                + " AND vigente = TRUE AND version >= 1"
                + " AND length(trim(valor)) > 100");

    assertThat(vigentes)
        .as("al menos una versión vigente del consentimiento con el texto completo")
        .isGreaterThanOrEqualTo(1);
  }

  /** Triangulación: cada fila de parámetro tiene clave, versión y actualizado_en. */
  @Test
  void filasDeParametroTienenVersionYActualizadoEn() throws SQLException {
    long incompletas =
        db.contar(
            "SELECT count(*) FROM parametro"
                + " WHERE clave IS NULL OR version IS NULL OR actualizado_en IS NULL");

    assertThat(incompletas).isZero();
    assertThat(db.contar("SELECT count(*) FROM parametro")).isGreaterThanOrEqualTo(7);
  }
}
