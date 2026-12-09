package com.globalodontologia.infrastructure.persistence;

import com.globalodontologia.domain.ConsentimientoVigente;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Lee el texto de consentimiento Ley 25.326 vigente de {@code parametro} (seed V002, RN-23). */
@Repository
public class ConsentimientoRepository {

  private static final String CLAVE = "consentimiento.ley_25326";

  private final JdbcTemplate jdbc;

  public ConsentimientoRepository(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public Optional<ConsentimientoVigente> vigente() {
    return jdbc
        .query(
            "SELECT version, valor FROM parametro WHERE clave = ? AND vigente = TRUE"
                + " ORDER BY version DESC LIMIT 1",
            (rs, fila) -> new ConsentimientoVigente(rs.getInt("version"), rs.getString("valor")),
            CLAVE)
        .stream()
        .findFirst();
  }
}
