package com.globalodontologia.infrastructure.persistence;

import com.globalodontologia.domain.Rol;
import com.globalodontologia.domain.Usuario;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

/**
 * Repositorio de usuarios sobre JDBC puro (DD-01: sin ORM). Es concreto, sin interfaz: la
 * orquestación de login vive en {@code application.AuthService} y este solo persiste.
 */
@Repository
public class UsuarioRepository {

  private static final String SELECT_BASE =
      "SELECT id, email, password_hash, nombre, rol, activo, debe_cambiar_password FROM usuario ";

  private static final RowMapper<Usuario> MAPEADOR = UsuarioRepository::mapear;

  private final JdbcTemplate jdbcTemplate;

  public UsuarioRepository(JdbcTemplate jdbcTemplate) {
    this.jdbcTemplate = jdbcTemplate;
  }

  /** Usuario por email (login único {@code uq_usuario_email}); vacío si no existe. */
  public Optional<Usuario> findByEmail(String email) {
    List<Usuario> resultados = jdbcTemplate.query(SELECT_BASE + "WHERE email = ?", MAPEADOR, email);
    return resultados.stream().findFirst();
  }

  /** Registra el acceso del personal actualizando {@code ultimo_acceso} (KB §Usuario). */
  public void actualizarUltimoAcceso(long id, Instant momento) {
    // pgjdbc no infiere el tipo de java.time.Instant en parámetros: se envía como Timestamp.
    jdbcTemplate.update(
        "UPDATE usuario SET ultimo_acceso = ? WHERE id = ?", Timestamp.from(momento), id);
  }

  /** Re-hashea la contraseña y limpia la marca de cambio obligatorio (spec «Cambio exitoso»). */
  public void actualizarPassword(long id, String passwordHash) {
    jdbcTemplate.update(
        "UPDATE usuario SET password_hash = ?, debe_cambiar_password = false WHERE id = ?",
        passwordHash,
        id);
  }

  /**
   * Id del usuario con ese email si sigue pendiente de contraseña inicial: {@code
   * debe_cambiar_password = TRUE} y hash igual al marcador {@link Usuario#PASSWORD_SIN_DEFINIR}.
   */
  public Optional<Long> idPendienteDePasswordInicial(String email) {
    List<Long> ids =
        jdbcTemplate.queryForList(
            "SELECT id FROM usuario WHERE email = ? AND debe_cambiar_password AND password_hash = ?",
            Long.class,
            email,
            Usuario.PASSWORD_SIN_DEFINIR);
    return ids.stream().findFirst();
  }

  /**
   * Aplica el hash de la contraseña inicial solo si el usuario sigue pendiente (UPDATE condicional:
   * nunca pisa una contraseña ya definida). Conserva {@code debe_cambiar_password = TRUE}.
   *
   * @return {@code true} si se actualizó la fila
   */
  public boolean asignarPasswordInicial(long id, String passwordHash) {
    int filas =
        jdbcTemplate.update(
            "UPDATE usuario SET password_hash = ?"
                + " WHERE id = ? AND debe_cambiar_password AND password_hash = ?",
            passwordHash,
            id,
            Usuario.PASSWORD_SIN_DEFINIR);
    return filas == 1;
  }

  private static Usuario mapear(ResultSet rs, int rowNum) throws SQLException {
    return new Usuario(
        rs.getLong("id"),
        rs.getString("email"),
        rs.getString("password_hash"),
        rs.getString("nombre"),
        // D8 (gotcha pgjdbc): el enum de BD llega como String y se parsea al enum de dominio.
        Rol.valueOf(rs.getString("rol")),
        rs.getBoolean("activo"),
        rs.getBoolean("debe_cambiar_password"));
  }
}
