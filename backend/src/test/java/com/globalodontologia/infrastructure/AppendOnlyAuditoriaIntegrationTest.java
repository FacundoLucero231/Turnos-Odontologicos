package com.globalodontologia.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/**
 * Spec audit-log — «Solo INSERT sobre auditoria_log en la sesión de la aplicación» y «Lectura del
 * log para trazabilidad» (DD-07 / RN-31): UPDATE y DELETE deben fallar con SQLState {@code 42501}
 * desde la sesión real de la aplicación, el INSERT válido persiste y las consultas por {@code
 * (usuario_id, fecha)} y {@code (recurso, recurso_id)} devuelven lo insertado (índices de V001).
 *
 * <p>Corre contra PostgreSQL 16 real con {@link DatabaseTestSupport}: cada operación destructiva se
 * ejecuta bajo savepoint y la fila se relee después para probar que quedó intacta.
 */
@SpringBootTest
@Transactional
class AppendOnlyAuditoriaIntegrationTest {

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

  /** Scenario «UPDATE rechazado desde la sesión de la aplicación»: 42501 y la fila intacta. */
  @Test
  void updateSobreAuditoriaLogEsRechazadoCon42501() throws SQLException {
    long id = insertarFila("LOGIN", "AUTH", null, null, null);
    String detalleOriginal = db.texto("SELECT detalle::text FROM auditoria_log WHERE id = ?", id);

    SQLException excepcion =
        db.esperarViolacion(
            "UPDATE sobre auditoria_log",
            "42501",
            () -> db.ejecutar("UPDATE auditoria_log SET detalle = '{}'::jsonb WHERE id = ?", id));

    assertThat(excepcion.getMessage()).contains("permission denied");
    assertThat(db.texto("SELECT detalle::text FROM auditoria_log WHERE id = ?", id))
        .as("la fila debe quedar intacta tras el UPDATE rechazado")
        .isEqualTo(detalleOriginal);
  }

  /** Scenario «DELETE rechazado desde la sesión de la aplicación»: 42501 y la fila intacta. */
  @Test
  void deleteSobreAuditoriaLogEsRechazadoCon42501() throws SQLException {
    long id = insertarFila("LOGIN_FALLIDO", "AUTH", null, null, null);

    SQLException excepcion =
        db.esperarViolacion(
            "DELETE sobre auditoria_log",
            "42501",
            () -> db.ejecutar("DELETE FROM auditoria_log WHERE id = ?", id));

    assertThat(excepcion.getMessage()).contains("permission denied");
    assertThat(db.contar("SELECT count(*) FROM auditoria_log WHERE id = ?", id))
        .as("la fila debe seguir existiendo tras el DELETE rechazado")
        .isEqualTo(1);
  }

  /** Scenario «INSERT aceptado» + «Consulta por usuario y fecha»: persiste y es consultable. */
  @Test
  void insertValidoPersisteYSeConsultaPorUsuarioYFecha() throws SQLException {
    long usuarioId = db.crearUsuario();
    long id = insertarFila("CAMBIO_PASSWORD", "AUTH", usuarioId, "127.0.0.1", null);

    assertThat(id).isPositive();
    assertThat(
            db.contar(
                "SELECT count(*) FROM auditoria_log"
                    + " WHERE usuario_id = ? AND fecha >= now() - interval '1 minute'",
                usuarioId))
        .as("la fila insertada debe volver por (usuario_id, fecha)")
        .isEqualTo(1);
    assertThat(db.texto("SELECT ip FROM auditoria_log WHERE id = ?", id)).isEqualTo("127.0.0.1");
  }

  /** Triangulación: la consulta por (recurso, recurso_id) también devuelve lo insertado. */
  @Test
  void insertValidoSeConsultaPorRecursoYRecursoId() throws SQLException {
    long recursoId = 4242L;
    long id = insertarFila("TURNO_ESTADO", "turno", null, null, recursoId);

    assertThat(
            db.contar(
                "SELECT count(*) FROM auditoria_log WHERE recurso = ? AND recurso_id = ?",
                "turno",
                recursoId))
        .as("la fila insertada debe volver por (recurso, recurso_id)")
        .isEqualTo(1);
    assertThat(db.texto("SELECT recurso FROM auditoria_log WHERE id = ?", id)).isEqualTo("turno");
  }

  /**
   * Fila de auditoría mínima para el escenario. Los campos opcionales nulos van como literal {@code
   * NULL} en el SQL (mismo motivo que C-03: no se depende de la inferencia de {@code Types.NULL} en
   * el bind de pgjdbc).
   */
  private long insertarFila(
      String accion, String recurso, Long usuarioId, String ip, Long recursoId)
      throws SQLException {
    String sql =
        String.format(
            "INSERT INTO auditoria_log (usuario_id, actor_tipo, accion, recurso, recurso_id, ip,"
                + " detalle) VALUES (%s, 'USUARIO', ?, ?, %s, %s,"
                + " '{\"origen\":\"test\"}'::jsonb) RETURNING id",
            usuarioId == null ? "NULL" : "?",
            recursoId == null ? "NULL" : "?",
            ip == null ? "NULL" : "?");
    List<Object> argumentos = new ArrayList<>();
    if (usuarioId != null) {
      argumentos.add(usuarioId);
    }
    argumentos.add(accion);
    argumentos.add(recurso);
    if (recursoId != null) {
      argumentos.add(recursoId);
    }
    if (ip != null) {
      argumentos.add(ip);
    }
    return db.insertar(sql, argumentos.toArray());
  }
}
