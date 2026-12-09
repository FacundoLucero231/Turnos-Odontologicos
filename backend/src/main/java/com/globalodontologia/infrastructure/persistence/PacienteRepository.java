package com.globalodontologia.infrastructure.persistence;

import com.globalodontologia.domain.Consentimiento;
import com.globalodontologia.domain.Paciente;
import com.globalodontologia.domain.PacienteRegistrado;
import com.globalodontologia.domain.PacienteResumen;
import com.globalodontologia.domain.Pagina;
import com.globalodontologia.domain.TextoBusqueda;
import com.globalodontologia.infrastructure.security.CifradorDatos;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.SqlParameterValue;
import org.springframework.stereotype.Repository;

/**
 * Acceso a datos de {@code paciente} (C-05, JDBC sin ORM): cifra DNI, teléfono, email, fecha de
 * nacimiento y número de afiliado al escribir y los descifra al leer (AES-256-GCM, design D1/D2);
 * calcula el índice ciego {@code dni_hash} (D3) y las columnas de búsqueda sin acentos (D6).
 */
@Repository
public class PacienteRepository {

  private static final String COLUMNAS =
      "id, nombre, apellido, dni, telefono, email, fecha_nacimiento, obra_social, nro_afiliado,"
          + " consentimiento_datos, consentimiento_fecha, consentimiento_version, clave_externa,"
          + " activo, dado_de_baja_en, creado_en, actualizado_en";

  private final JdbcTemplate jdbc;
  private final CifradorDatos cifrador;

  private final RowMapper<PacienteRegistrado> mapeador = this::mapear;

  public PacienteRepository(JdbcTemplate jdbc, CifradorDatos cifrador) {
    this.jdbc = jdbc;
    this.cifrador = cifrador;
  }

  public Optional<PacienteRegistrado> findById(long id) {
    return primero("WHERE id = ?", id);
  }

  public Optional<PacienteRegistrado> findByClaveExterna(String claveExterna) {
    return primero("WHERE clave_externa = ?", claveExterna);
  }

  /** Busca por DNI normalizado vía índice ciego; incluye pacientes dados de baja. */
  public Optional<PacienteRegistrado> findByDni(String dniNormalizado) {
    return primero("WHERE dni_hash = ?", cifrador.hmac(dniNormalizado));
  }

  /** Inserta el paciente y devuelve su id. */
  public long insertar(Paciente p, String claveExterna, Consentimiento consentimiento) {
    Long id =
        jdbc.queryForObject(
            "INSERT INTO paciente (nombre, apellido, dni, dni_hash, telefono, email,"
                + " fecha_nacimiento, obra_social, nro_afiliado, consentimiento_datos,"
                + " consentimiento_fecha, consentimiento_version, clave_externa,"
                + " apellido_busqueda, nombre_busqueda)"
                + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) RETURNING id",
            Long.class,
            texto(p.nombre()),
            texto(p.apellido()),
            texto(cifrador.cifrar(p.dni())),
            texto(p.dni() == null ? null : cifrador.hmac(p.dni())),
            texto(cifrador.cifrar(p.telefono())),
            texto(cifrador.cifrar(p.email())),
            texto(cifrador.cifrar(fechaTexto(p))),
            texto(p.obraSocial()),
            texto(cifrador.cifrar(p.nroAfiliado())),
            consentimiento.otorgado(),
            fecha(consentimiento.fecha()),
            entero(consentimiento.version()),
            texto(claveExterna),
            texto(TextoBusqueda.normalizar(p.apellido())),
            texto(TextoBusqueda.normalizar(p.nombre())));
    return id;
  }

  /** Reemplaza los datos editables y el consentimiento; marca {@code actualizado_en}. */
  public void actualizar(long id, Paciente p, Consentimiento consentimiento) {
    jdbc.update(
        "UPDATE paciente SET nombre = ?, apellido = ?, dni = ?, dni_hash = ?, telefono = ?,"
            + " email = ?, fecha_nacimiento = ?, obra_social = ?, nro_afiliado = ?,"
            + " consentimiento_datos = ?, consentimiento_fecha = ?, consentimiento_version = ?,"
            + " apellido_busqueda = ?, nombre_busqueda = ?, actualizado_en = clock_timestamp()"
            + " WHERE id = ?",
        texto(p.nombre()),
        texto(p.apellido()),
        texto(cifrador.cifrar(p.dni())),
        texto(p.dni() == null ? null : cifrador.hmac(p.dni())),
        texto(cifrador.cifrar(p.telefono())),
        texto(cifrador.cifrar(p.email())),
        texto(cifrador.cifrar(fechaTexto(p))),
        texto(p.obraSocial()),
        texto(cifrador.cifrar(p.nroAfiliado())),
        consentimiento.otorgado(),
        fecha(consentimiento.fecha()),
        entero(consentimiento.version()),
        texto(TextoBusqueda.normalizar(p.apellido())),
        texto(TextoBusqueda.normalizar(p.nombre())),
        id);
  }

  /** Baja lógica: {@code activo = false} y fecha de baja. */
  public void marcarBaja(long id) {
    jdbc.update(
        "UPDATE paciente SET activo = FALSE, dado_de_baja_en = clock_timestamp(),"
            + " actualizado_en = clock_timestamp() WHERE id = ?",
        id);
  }

  /** Reactivación: {@code activo = true} y fecha de baja en NULL. */
  public void reactivar(long id) {
    jdbc.update(
        "UPDATE paciente SET activo = TRUE, dado_de_baja_en = NULL,"
            + " actualizado_en = clock_timestamp() WHERE id = ?",
        id);
  }

  /**
   * Búsqueda paginada (páginas desde 0): términos numéricos ⇒ DNI exacto por índice ciego; el resto
   * ⇒ prefijo sin acentos de apellido, nombre o «apellido nombre».
   */
  public Pagina<PacienteResumen> buscar(
      String termino, boolean incluirInactivos, int pagina, int tamano) {
    List<Object> argumentos = new ArrayList<>();
    StringBuilder where = new StringBuilder(" WHERE TRUE");
    if (!incluirInactivos) {
      where.append(" AND activo");
    }
    String dni = TextoBusqueda.comoDni(termino);
    String normalizado = TextoBusqueda.normalizar(termino);
    if (dni != null) {
      where.append(" AND dni_hash = ?");
      argumentos.add(cifrador.hmac(dni));
    } else if (!normalizado.isEmpty()) {
      String patron = escaparLike(normalizado) + "%";
      where.append(
          " AND (apellido_busqueda LIKE ? OR nombre_busqueda LIKE ?"
              + " OR (apellido_busqueda || ' ' || nombre_busqueda) LIKE ?)");
      argumentos.add(patron);
      argumentos.add(patron);
      argumentos.add(patron);
    }
    Long total =
        jdbc.queryForObject(
            "SELECT count(*) FROM paciente" + where, Long.class, argumentos.toArray());
    List<Object> conPagina = new ArrayList<>(argumentos);
    conPagina.add(tamano);
    conPagina.add((long) pagina * tamano);
    List<PacienteResumen> contenido =
        jdbc.query(
            "SELECT id, nombre, apellido, dni, telefono, email, activo FROM paciente"
                + where
                + " ORDER BY apellido_busqueda, nombre_busqueda, id LIMIT ? OFFSET ?",
            (rs, fila) ->
                new PacienteResumen(
                    rs.getLong("id"),
                    rs.getString("nombre"),
                    rs.getString("apellido"),
                    cifrador.descifrar(rs.getString("dni")),
                    cifrador.descifrar(rs.getString("telefono")),
                    cifrador.descifrar(rs.getString("email")),
                    rs.getBoolean("activo")),
            conPagina.toArray());
    return new Pagina<>(contenido, pagina, tamano, total == null ? 0 : total);
  }

  private Optional<PacienteRegistrado> primero(String condicion, Object argumento) {
    return jdbc
        .query("SELECT " + COLUMNAS + " FROM paciente " + condicion, mapeador, argumento)
        .stream()
        .findFirst();
  }

  private PacienteRegistrado mapear(ResultSet rs, int fila) throws SQLException {
    String fechaNacimiento = cifrador.descifrar(rs.getString("fecha_nacimiento"));
    Integer version = (Integer) rs.getObject("consentimiento_version");
    boolean otorgado = rs.getBoolean("consentimiento_datos");
    Paciente datos =
        new Paciente(
            rs.getString("nombre"),
            rs.getString("apellido"),
            cifrador.descifrar(rs.getString("dni")),
            cifrador.descifrar(rs.getString("telefono")),
            cifrador.descifrar(rs.getString("email")),
            fechaNacimiento == null ? null : LocalDate.parse(fechaNacimiento),
            rs.getString("obra_social"),
            cifrador.descifrar(rs.getString("nro_afiliado")),
            otorgado);
    return new PacienteRegistrado(
        rs.getLong("id"),
        datos,
        rs.getString("clave_externa"),
        rs.getBoolean("activo"),
        rs.getObject("dado_de_baja_en", OffsetDateTime.class),
        new Consentimiento(
            otorgado, version, rs.getObject("consentimiento_fecha", OffsetDateTime.class)),
        rs.getObject("creado_en", OffsetDateTime.class),
        rs.getObject("actualizado_en", OffsetDateTime.class));
  }

  private static String fechaTexto(Paciente p) {
    return p.fechaNacimiento() == null ? null : p.fechaNacimiento().toString();
  }

  private static String escaparLike(String valor) {
    return valor.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
  }

  // Parámetros nulos tipados: no se depende de cómo pgjdbc infiere Types.NULL en el bind.
  private static SqlParameterValue texto(String valor) {
    return new SqlParameterValue(Types.VARCHAR, valor);
  }

  private static SqlParameterValue entero(Integer valor) {
    return new SqlParameterValue(Types.INTEGER, valor);
  }

  private static SqlParameterValue fecha(OffsetDateTime valor) {
    return new SqlParameterValue(Types.TIMESTAMP_WITH_TIMEZONE, valor);
  }
}
