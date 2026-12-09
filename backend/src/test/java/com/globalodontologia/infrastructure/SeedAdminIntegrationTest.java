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
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

/**
 * Spec initial-seed-data — Usuario ADMIN provisorio con cambio obligatorio de contraseña (KB {@code
 * 04_modelo_de_datos.md} §Seed data), enum de roles ADMIN/ASISTENTE (V001) y profesional por
 * defecto vinculado al admin (design.md decisión 4).
 */
@SpringBootTest
@Transactional
class SeedAdminIntegrationTest {

  /** INSERT del admin provisorio en V002: captura hash, rol, activo y debe_cambiar_password. */
  private static final Pattern INSERT_ADMIN =
      Pattern.compile(
          "INSERT INTO usuario \\(email, password_hash, nombre, rol, activo,"
              + " debe_cambiar_password\\)\\s+VALUES \\(\\s*'admin@consultorio\\.local',"
              + "\\s*'(?<hash>[^']+)',\\s*'[^']*',\\s*'(?<rol>[^']+)',"
              + "\\s*(?<activo>TRUE|FALSE),\\s*(?<debeCambiar>TRUE|FALSE)\\s*\\)",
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

  /**
   * Escenario "Usuario admin presente tras el seed": la migración V002 inserta exactamente un ADMIN
   * provisorio con cambio de contraseña obligatorio. Se verifica el script de migración y no la
   * fila viva: en la base de desarrollo compartida el admin cambia su contraseña (flag en false),
   * estado mutable que no es contrato del seed.
   */
  @Test
  void migracionSembrarAdminMarcadoParaCambiarPassword() throws IOException {
    Matcher insertAdmin = INSERT_ADMIN.matcher(leerV002());

    assertThat(insertAdmin.find()).as("V002 inserta el usuario admin provisorio").isTrue();
    assertThat(insertAdmin.group("rol")).isEqualTo("ADMIN");
    assertThat(insertAdmin.group("activo")).isEqualToIgnoringCase("TRUE");
    assertThat(insertAdmin.group("debeCambiar"))
        .as("debe_cambiar_password = TRUE en el seed (cambio obligatorio en el primer login)")
        .isEqualToIgnoringCase("TRUE");
    assertThat(insertAdmin.find()).as("un único INSERT de usuario ADMIN en el seed").isFalse();
  }

  /**
   * Decisión 2026-12-09 (repo público): el seed NO publica ninguna contraseña. El hash del admin es
   * el marcador inutilizable {@link Usuario#PASSWORD_SIN_DEFINIR}, que no es un hash BCrypt y no
   * coincide con ninguna contraseña; la inicial llega por {@code ADMIN_INITIAL_PASSWORD}.
   */
  @Test
  void migracionSembrarMarcadorSinPasswordEnLugarDeUnHash() throws IOException {
    Matcher insertAdmin = INSERT_ADMIN.matcher(leerV002());
    assertThat(insertAdmin.find()).isTrue();
    String hash = insertAdmin.group("hash");

    assertThat(hash).isEqualTo(Usuario.PASSWORD_SIN_DEFINIR);
    assertThat(hash).doesNotStartWith("$2");
    BCryptPasswordEncoder bcrypt = new BCryptPasswordEncoder();
    assertThat(bcrypt.matches("", hash)).isFalse();
    assertThat(bcrypt.matches(hash, hash)).isFalse();
    assertThat(bcrypt.matches("cualquier-clave", hash)).isFalse();
  }

  /** Ningún comentario del seed expone credenciales: solo remite a la variable de entorno. */
  @Test
  void migracionNoDocumentaCredencialesEnClaro() throws IOException {
    String v002 = leerV002();

    assertThat(v002).contains("ADMIN_INITIAL_PASSWORD");
    assertThat(v002).doesNotContainPattern("admin@consultorio\\.local\\s*/");
  }

  /**
   * Estado aplicado por Flyway, estable ante el uso de la base: el admin sembrado existe, es ADMIN
   * y activo; su hash es el marcador (aún sin contraseña inicial) o un BCrypt (ya definida). No se
   * asume cuál: depende de la instalación.
   */
  @Test
  void adminSembradoExisteActivoConMarcadorOHashBcrypt() throws SQLException {
    long admins =
        db.contar(
            "SELECT count(*) FROM usuario"
                + " WHERE email = 'admin@consultorio.local' AND rol = 'ADMIN' AND activo = TRUE");
    String hash =
        db.texto("SELECT password_hash FROM usuario WHERE email = 'admin@consultorio.local'");

    assertThat(admins).isEqualTo(1);
    assertThat(hash.equals(Usuario.PASSWORD_SIN_DEFINIR) || hash.startsWith("$2"))
        .as("hash del admin: marcador inutilizable o BCrypt")
        .isTrue();
  }

  /** Escenario "Roles y prestaciones base": el enum de roles contiene ADMIN y ASISTENTE. */
  @Test
  void enumDeRolesContieneAdminYAsistente() throws SQLException {
    long valores =
        db.contar(
            "SELECT count(*) FROM pg_enum"
                + " WHERE enumtypid = 'rol'::regtype"
                + " AND enumlabel IN ('ADMIN', 'ASISTENTE')");

    assertThat(valores).isEqualTo(2);
  }

  /** Decisión 4 del design: el profesional por defecto queda vinculado al usuario ADMIN. */
  @Test
  void profesionalPorDefectoVinculadoAlAdmin() throws SQLException {
    long profesionales =
        db.contar(
            "SELECT count(*) FROM profesional p"
                + " JOIN usuario u ON u.id = p.usuario_id"
                + " WHERE u.email = 'admin@consultorio.local' AND p.activo = TRUE");

    assertThat(profesionales)
        .as("el profesional por defecto referencia al usuario ADMIN (FK profesional.usuario_id)")
        .isEqualTo(1);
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
