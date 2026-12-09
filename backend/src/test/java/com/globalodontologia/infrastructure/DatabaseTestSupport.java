package com.globalodontologia.infrastructure;

import static org.assertj.core.api.Assertions.fail;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Savepoint;
import java.sql.Statement;
import java.util.UUID;
import javax.sql.DataSource;
import org.springframework.jdbc.datasource.DataSourceUtils;

/**
 * Soporte JDBC para los tests de integración contra PostgreSQL 16 real (compose de C-01; sin H2 ni
 * Testcontainers — design.md decisión 8).
 *
 * <p>Cada test corre dentro de la transacción de Spring ({@code @Transactional}) y se revierte al
 * terminar: los fixtures que crea no quedan en la base compartida entre corridas. Las violaciones
 * de constraint esperadas se ejecutan bajo savepoint, de modo que la transacción siga usable
 * después del fallo (si no, PostgreSQL la aborta con {@code 25P02}).
 */
final class DatabaseTestSupport implements AutoCloseable {

  /** Bloque de SQL que se espera que falle; se ejecuta bajo savepoint. */
  @FunctionalInterface
  interface AccionSql {
    void ejecutar() throws SQLException;
  }

  private final DataSource dataSource;
  private Connection conexion;

  DatabaseTestSupport(DataSource dataSource) {
    this.dataSource = dataSource;
  }

  /**
   * Ejecuta {@code accion} esperando una violación de constraint con el SQLState indicado (p. ej.
   * {@code 23505} unique_violation, {@code 23503} foreign_key_violation, {@code 22P02}
   * invalid_text_representation). Si no falla, el test falla. Devuelve la excepción para poder
   * asertar sobre el nombre del constraint; luego restaura la transacción vía savepoint.
   */
  SQLException esperarViolacion(String descripcion, String sqlStateEsperado, AccionSql accion)
      throws SQLException {
    Savepoint savepoint = conexion().setSavepoint();
    try {
      accion.ejecutar();
      conexion().rollback(savepoint);
      return fail(
          "Se esperaba una violación (%s) al ejecutar: %s, pero la operación fue aceptada",
          sqlStateEsperado, descripcion);
    } catch (SQLException excepcion) {
      conexion().rollback(savepoint);
      if (!sqlStateEsperado.equals(excepcion.getSQLState())) {
        return fail(
            "Se esperaba SQLState %s (%s) pero llegó %s: %s",
            sqlStateEsperado,
            descripcion,
            excepcion.getSQLState(),
            excepcion.getMessage(),
            excepcion);
      }
      return excepcion;
    }
  }

  /** Ejecuta un INSERT ... RETURNING id y devuelve el id insertado. */
  long insertar(String sql, Object... parametros) throws SQLException {
    try (PreparedStatement sentencia =
        conexion().prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
      sentarParametros(sentencia, parametros);
      sentencia.executeUpdate();
      try (ResultSet claves = sentencia.getGeneratedKeys()) {
        if (!claves.next()) {
          throw new SQLException("El INSERT no devolvió id: " + sql);
        }
        return claves.getLong(1);
      }
    }
  }

  /** Ejecuta un INSERT/UPDATE/DELETE y devuelve las filas afectadas. */
  int ejecutar(String sql, Object... parametros) throws SQLException {
    try (PreparedStatement sentencia = conexion().prepareStatement(sql)) {
      sentarParametros(sentencia, parametros);
      return sentencia.executeUpdate();
    }
  }

  /**
   * Ejecuta un script SQL completo (varias sentencias separadas por «;», como el archivo de
   * migración {@code V002__seed.sql}) vía protocolo simple. Los comentarios {@code --} del archivo
   * los interpreta el servidor, no el driver.
   */
  void ejecutarScript(String script) throws SQLException {
    try (Statement sentencia = conexion().createStatement()) {
      sentencia.execute(script);
    }
  }

  /** Ejecuta una consulta escalar que devuelve un entero (conteos, existencias). */
  long contar(String sql, Object... parametros) throws SQLException {
    try (PreparedStatement sentencia = conexion().prepareStatement(sql)) {
      sentarParametros(sentencia, parametros);
      try (ResultSet resultado = sentencia.executeQuery()) {
        if (!resultado.next()) {
          throw new SQLException("La consulta no devolvió filas: " + sql);
        }
        return resultado.getLong(1);
      }
    }
  }

  /** Devuelve la primera columna de la primera fila como texto (para consultas abiertas). */
  String texto(String sql, Object... parametros) throws SQLException {
    try (PreparedStatement sentencia = conexion().prepareStatement(sql)) {
      sentarParametros(sentencia, parametros);
      try (ResultSet resultado = sentencia.executeQuery()) {
        if (!resultado.next()) {
          return null;
        }
        return resultado.getString(1);
      }
    }
  }

  /** Crea un usuario de prueba con email único (rol ADMIN); se revierte con la transacción. */
  long crearUsuario() throws SQLException {
    return insertar(
        "INSERT INTO usuario (email, password_hash, nombre, rol)"
            + " VALUES (?, 'hash-de-prueba', 'Usuario de prueba', 'ADMIN')",
        emailUnico());
  }

  /** Crea un paciente de prueba; se revierte con la transacción. */
  long crearPaciente() throws SQLException {
    String sufijo = sufijoUnico();
    return insertar(
        "INSERT INTO paciente (nombre, apellido, dni) VALUES ('Prueba', ?, ?)",
        "Paciente-" + sufijo,
        sufijo);
  }

  /**
   * Crea un profesional de prueba vinculado al usuario indicado; se revierte con la transacción.
   */
  long crearProfesional(long usuarioId) throws SQLException {
    return insertar(
        "INSERT INTO profesional (usuario_id, matricula) VALUES (?, ?)",
        usuarioId,
        "MAT-" + sufijoUnico());
  }

  /** Crea una prestación de prueba; se revierte con la transacción. */
  long crearPrestacion() throws SQLException {
    return insertar(
        "INSERT INTO prestacion (nombre, duracion_min) VALUES (?, 30)",
        "Prestación-" + sufijoUnico());
  }

  @Override
  public void close() {
    if (conexion != null) {
      DataSourceUtils.releaseConnection(conexion, dataSource);
      conexion = null;
    }
  }

  private Connection conexion() throws SQLException {
    if (conexion == null) {
      // Participa de la transacción del test (@Transactional) si la hay; si no, abre una propia.
      conexion = DataSourceUtils.getConnection(dataSource);
    }
    return conexion;
  }

  private void sentarParametros(PreparedStatement sentencia, Object... parametros)
      throws SQLException {
    for (int indice = 0; indice < parametros.length; indice++) {
      sentencia.setObject(indice + 1, parametros[indice]);
    }
  }

  private String emailUnico() {
    return "prueba-" + sufijoUnico() + "@globalodontologia.test";
  }

  private String sufijoUnico() {
    return UUID.randomUUID().toString().substring(0, 8);
  }
}
