package com.globalodontologia.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import com.globalodontologia.domain.Usuario;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/**
 * V006 (decisión 2026-12-09): siembra idempotente del usuario ASISTENTE inicial con el marcador
 * inutilizable; su contraseña inicial llega por {@code ASISTENTE_INITIAL_PASSWORD}. Se verifica el
 * script y la existencia de la fila (sin asumir hash ni flag, que cambian en uso real).
 */
@SpringBootTest
@Transactional
class SeedAsistenteIntegrationTest {

  private static final Pattern INSERT_ASISTENTE =
      Pattern.compile(
          "INSERT INTO usuario \\(email, password_hash, nombre, rol, activo,"
              + " debe_cambiar_password\\)\\s+VALUES \\(\\s*'asistente@consultorio\\.local',"
              + "\\s*'(?<hash>[^']+)',\\s*'(?<nombre>[^']*)',\\s*'(?<rol>[^']+)',"
              + "\\s*(?<activo>TRUE|FALSE),\\s*(?<debeCambiar>TRUE|FALSE)\\s*\\)"
              + "\\s*ON CONFLICT \\(email\\) DO NOTHING",
          Pattern.CASE_INSENSITIVE);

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

  /** V006 inserta al asistente con el marcador, cambio obligatorio y ON CONFLICT DO NOTHING. */
  @Test
  void migracionSembrarAsistenteConMarcadorYCambioObligatorio() throws IOException {
    Matcher insert = INSERT_ASISTENTE.matcher(leerV006());

    assertThat(insert.find()).as("V006 inserta el asistente de forma idempotente").isTrue();
    assertThat(insert.group("hash")).isEqualTo(Usuario.PASSWORD_SIN_DEFINIR);
    assertThat(insert.group("nombre")).isEqualTo("Asistente");
    assertThat(insert.group("rol")).isEqualTo("ASISTENTE");
    assertThat(insert.group("activo")).isEqualToIgnoringCase("TRUE");
    assertThat(insert.group("debeCambiar")).isEqualToIgnoringCase("TRUE");
  }

  /** Estado aplicado: el asistente sembrado existe exactamente una vez con rol ASISTENTE. */
  @Test
  void asistenteSembradoExisteConRolAsistente() throws SQLException {
    long asistentes =
        db.contar(
            "SELECT count(*) FROM usuario"
                + " WHERE email = 'asistente@consultorio.local' AND rol = 'ASISTENTE'");

    assertThat(asistentes).isEqualTo(1);
  }

  /** V006 quedó aplicada con éxito en el historial de Flyway. */
  @Test
  void v006AplicadaEnElHistorial() throws SQLException {
    long aplicadas =
        db.contar("SELECT count(*) FROM flyway_schema_history WHERE version = '006' AND success");

    assertThat(aplicadas).isEqualTo(1);
  }

  private String leerV006() throws IOException {
    try (InputStream flujo =
        getClass().getResourceAsStream("/db/migration/V006__seed_asistente.sql")) {
      if (flujo == null) {
        throw new IOException("No se encontró /db/migration/V006__seed_asistente.sql");
      }
      return new String(flujo.readAllBytes(), StandardCharsets.UTF_8);
    }
  }
}
