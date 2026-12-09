package com.globalodontologia.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * Spec core-data-model — Migración inicial del esquema de la Fase 1a: {@code V001} crea las 12
 * tablas con sus columnas y nulos según {@code knowledge-base/04_modelo_de_datos.md}, sin ninguna
 * columna de tenant (DD-09).
 */
@SpringBootTest
class SchemaMigrationIntegrationTest {

  private static final List<String> TABLAS_FASE_1A =
      List.of(
          "usuario",
          "paciente",
          "profesional",
          "horario_profesional",
          "bloqueo_agenda",
          "prestacion",
          "turno",
          "recordatorio",
          "auditoria_log",
          "ficha_clinica",
          "odontograma_estado",
          "evolucion");

  @Autowired private DataSource dataSource;

  /** Escenario "Base nueva con migración aplicada": las 12 tablas de la Fase 1a existen. */
  @Test
  void migracionCreaLas12TablasDeLaFase1a() throws SQLException {
    Set<String> tablas = tablasDeUsuario();

    assertThat(tablas)
        .as("tablas creadas por V001 sobre la base pública")
        .containsAll(TABLAS_FASE_1A);
  }

  /** Triangulación: columnas clave de usuario, turno y ficha_clínica según el modelo de datos. */
  @Test
  void tablasTienenLasColumnasDelModeloDeDatos() throws SQLException {
    assertThat(columnasDe("usuario"))
        .contains("id", "email", "password_hash", "nombre", "rol", "activo", "creado_en");
    assertThat(columnasDe("turno"))
        .contains(
            "id",
            "paciente_id",
            "profesional_id",
            "prestacion_id",
            "fecha_hora_inicio",
            "fecha_hora_fin",
            "estado",
            "origen",
            "token_autogestion",
            "token_expira",
            "clave_externa",
            "notas",
            "creado_por",
            "creado_en",
            "actualizado_en");
    assertThat(columnasDe("ficha_clinica"))
        .contains(
            "paciente_id", "anamnesis", "consentimiento_firmado", "creado_en", "actualizado_en");
    assertThat(columnasDe("auditoria_log"))
        .contains("id", "fecha", "usuario_id", "actor_tipo", "accion", "recurso", "recurso_id");
  }

  /** Triangulación: los nulos marcados como obligatorios en la KB lo son de verdad. */
  @Test
  void columnasObligatoriasDelModeloSonNotNull() throws SQLException {
    assertThat(esNotNull("usuario", "email")).isTrue();
    assertThat(esNotNull("usuario", "password_hash")).isTrue();
    assertThat(esNotNull("usuario", "rol")).isTrue();
    assertThat(esNotNull("turno", "paciente_id")).isTrue();
    assertThat(esNotNull("turno", "fecha_hora_inicio")).isTrue();
    assertThat(esNotNull("turno", "estado")).isTrue();
    assertThat(esNotNull("prestacion", "duracion_min")).isTrue();
    assertThat(esNotNull("auditoria_log", "fecha")).isTrue();
    // Alta manual del admin: turno sin clave_externa y sin creador (reserva pública) es válido
    assertThat(esNotNull("turno", "clave_externa")).isFalse();
    assertThat(esNotNull("turno", "creado_por")).isFalse();
  }

  private Set<String> tablasDeUsuario() throws SQLException {
    Set<String> tablas = new HashSet<>();
    try (Connection conexion = dataSource.getConnection();
        PreparedStatement sentencia =
            conexion.prepareStatement(
                "SELECT table_name FROM information_schema.tables"
                    + " WHERE table_schema = 'public' AND table_type = 'BASE TABLE'");
        ResultSet resultado = sentencia.executeQuery()) {
      while (resultado.next()) {
        tablas.add(resultado.getString(1));
      }
    }
    return tablas;
  }

  private Set<String> columnasDe(String tabla) throws SQLException {
    Set<String> columnas = new HashSet<>();
    try (Connection conexion = dataSource.getConnection();
        PreparedStatement sentencia =
            conexion.prepareStatement(
                "SELECT column_name FROM information_schema.columns"
                    + " WHERE table_schema = 'public' AND table_name = ?")) {
      sentencia.setString(1, tabla);
      try (ResultSet resultado = sentencia.executeQuery()) {
        while (resultado.next()) {
          columnas.add(resultado.getString(1));
        }
      }
    }
    return columnas;
  }

  private boolean esNotNull(String tabla, String columna) throws SQLException {
    try (Connection conexion = dataSource.getConnection();
        PreparedStatement sentencia =
            conexion.prepareStatement(
                "SELECT is_nullable FROM information_schema.columns"
                    + " WHERE table_schema = 'public' AND table_name = ? AND column_name = ?")) {
      sentencia.setString(1, tabla);
      sentencia.setString(2, columna);
      try (ResultSet resultado = sentencia.executeQuery()) {
        assertThat(resultado.next()).as("la columna %s.%s existe", tabla, columna).isTrue();
        return "NO".equalsIgnoreCase(resultado.getString(1));
      }
    }
  }
}
