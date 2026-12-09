package com.globalodontologia.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.SQLException;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * Spec core-data-model — Single-tenant sin campo de tenant (DD-09 / PQ-08 resuelta 2026-12-04):
 * ninguna tabla, columna, constraint ni índice del esquema anticipa un aislamiento por tenant.
 *
 * <p>Es una guarda de regresión: el esquema se construyó sin tenant desde la tarea 1.1, así que el
 * test nace en verde y protege los cambios posteriores del proyecto.
 */
@SpringBootTest
class SingleTenantSchemaIntegrationTest {

  @Autowired private DataSource dataSource;

  /** Escenario "Inspección del esquema": no existe ninguna columna de tenant. */
  @Test
  void ningunaTablaTieneColumnaDeTenant() throws SQLException {
    try (var conexion = dataSource.getConnection();
        var sentencia =
            conexion.prepareStatement(
                "SELECT count(*) FROM information_schema.columns"
                    + " WHERE table_schema NOT IN ('pg_catalog', 'information_schema')"
                    + " AND column_name ILIKE '%tenant%'");
        var resultado = sentencia.executeQuery()) {
      resultado.next();
      assertThat(resultado.getLong(1))
          .as("columnas con 'tenant' en el nombre en todo el esquema de usuario")
          .isZero();
    }
  }

  /** Triangulación: tampoco hay tablas ni constraints que anticipen un tenant (DD-09). */
  @Test
  void niTablasNiConstraintsDeTenant() throws SQLException {
    try (var conexion = dataSource.getConnection()) {
      try (var sentencia =
              conexion.prepareStatement(
                  "SELECT count(*) FROM information_schema.tables"
                      + " WHERE table_schema NOT IN ('pg_catalog', 'information_schema')"
                      + " AND table_name ILIKE '%tenant%'");
          var resultado = sentencia.executeQuery()) {
        resultado.next();
        assertThat(resultado.getLong(1)).as("tablas con 'tenant' en el nombre").isZero();
      }

      try (var sentencia =
              conexion.prepareStatement(
                  "SELECT count(*) FROM pg_constraint"
                      + " WHERE conname ILIKE '%tenant%'"
                      + " AND connamespace = 'public'::regnamespace");
          var resultado = sentencia.executeQuery()) {
        resultado.next();
        assertThat(resultado.getLong(1)).as("constraints con 'tenant' en el nombre").isZero();
      }
    }
  }
}
