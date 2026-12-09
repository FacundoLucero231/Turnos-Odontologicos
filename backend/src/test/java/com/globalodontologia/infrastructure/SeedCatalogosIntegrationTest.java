package com.globalodontologia.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.SQLException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/**
 * Spec initial-seed-data — Roles, prestaciones base y horarios por defecto del consultorio
 * (Suposición PQ-07): 6 prestaciones con duración y precio, y 6 horarios semanales no solapados
 * (L-V 09:00-18:00, S 09:00-13:00) del profesional por defecto.
 */
@SpringBootTest
@Transactional
class SeedCatalogosIntegrationTest {

  private static final List<String> PRESTACIONES_BASE =
      List.of(
          "Control", "Limpieza", "Obturación", "Extracción", "Endodoncia", "Ortodoncia (control)");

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

  /** Escenario "Prestaciones base cargadas": exactamente 6, activas, con duración y precio. */
  @Test
  void prestacionesBaseCargadas() throws SQLException {
    long activas =
        db.contar(
            "SELECT count(*) FROM prestacion"
                + " WHERE activa = TRUE AND duracion_min > 0 AND precio > 0");

    assertThat(activas).as("6 prestaciones activas con duracion_min > 0 y precio > 0").isEqualTo(6);

    Set<String> nombres = nombresDePrestaciones();
    assertThat(nombres).containsExactlyInAnyOrderElementsOf(PRESTACIONES_BASE);
  }

  /**
   * Horarios del profesional sembrado (usuario admin@consultorio.local); se acota a él para que
   * otros profesionales de la base de desarrollo no afecten los conteos.
   */
  private static final String HORARIOS_DEL_DEFAULT =
      " FROM horario_profesional h"
          + " JOIN profesional p ON p.id = h.profesional_id"
          + " JOIN usuario u ON u.id = p.usuario_id"
          + " WHERE u.email = 'admin@consultorio.local'";

  /** Escenario "Horarios por defecto presentes": 5 de L-V de 09:00 a 18:00 y 1 el sábado. */
  @Test
  void horariosPorDefectoDelProfesional() throws SQLException {
    long total = db.contar("SELECT count(*)" + HORARIOS_DEL_DEFAULT);
    long lunesAViernes =
        db.contar(
            "SELECT count(*)"
                + HORARIOS_DEL_DEFAULT
                + " AND h.dia_semana BETWEEN 1 AND 5"
                + " AND h.hora_inicio = '09:00' AND h.hora_fin = '18:00'");
    long sabados =
        db.contar(
            "SELECT count(*)"
                + HORARIOS_DEL_DEFAULT
                + " AND h.dia_semana = 6"
                + " AND h.hora_inicio = '09:00' AND h.hora_fin = '13:00'");

    assertThat(total).as("6 filas de horario_profesional del profesional por defecto").isEqualTo(6);
    assertThat(lunesAViernes).as("lunes a viernes 09:00-18:00").isEqualTo(5);
    assertThat(sabados).as("sábado 09:00-13:00").isEqualTo(1);
  }

  /** Triangulación: los 6 horarios son del profesional por defecto y no se solapan entre sí. */
  @Test
  void horariosDelProfesionalDefaultNoSeSolapan() throws SQLException {
    long delDefault = db.contar("SELECT count(*)" + HORARIOS_DEL_DEFAULT);
    long diasDistintos = db.contar("SELECT count(DISTINCT h.dia_semana)" + HORARIOS_DEL_DEFAULT);
    long franjasInvalidas =
        db.contar("SELECT count(*)" + HORARIOS_DEL_DEFAULT + " AND h.hora_fin <= h.hora_inicio");
    long filasConDiaRepetido =
        db.contar(
            "SELECT count(*) FROM (SELECT h.dia_semana"
                + HORARIOS_DEL_DEFAULT
                + " GROUP BY h.dia_semana HAVING count(*) > 1) duplicados");

    assertThat(delDefault).as("los 6 horarios pertenecen al profesional por defecto").isEqualTo(6);
    assertThat(diasDistintos).as("un solo horario por día: sin solapamiento").isEqualTo(6);
    assertThat(franjasInvalidas).as("hora_fin siempre posterior a hora_inicio").isZero();
    assertThat(filasConDiaRepetido).isZero();
  }

  private Set<String> nombresDePrestaciones() throws SQLException {
    HashSet<String> nombres = new HashSet<>();
    try (var conexion = dataSource.getConnection();
        var sentencia =
            conexion.prepareStatement("SELECT nombre FROM prestacion WHERE activa = TRUE");
        var resultado = sentencia.executeQuery()) {
      while (resultado.next()) {
        nombres.add(resultado.getString(1));
      }
    }
    return nombres;
  }
}
