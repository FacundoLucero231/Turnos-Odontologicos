package com.globalodontologia.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.globalodontologia.infrastructure.persistence.AuditService;
import java.util.Map;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/** Tarea 1.3 (design D6): helper de auditoría de configuración con shape único del detalle. */
@SpringBootTest
@Transactional
class AuditConfiguracionIntegrationTest {

  @Autowired private AuditService audit;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private DataSource dataSource;
  @Autowired private ObjectMapper json;

  @Test
  void altaAuditaConfigAltaConRecursoUsuarioYDetalle() throws Exception {
    long usuario;
    try (DatabaseTestSupport db = new DatabaseTestSupport(dataSource)) {
      usuario = db.crearUsuario();
    }
    audit.auditarConfiguracion(
        AuditService.ACCION_CONFIG_ALTA,
        AuditService.RECURSO_PRESTACION,
        4242L,
        usuario,
        Map.of("despues", Map.of("nombre", "X")));

    Map<String, Object> fila =
        jdbc.queryForMap(
            "SELECT accion, recurso, actor_tipo, usuario_id, detalle::text AS d FROM auditoria_log"
                + " WHERE recurso = 'prestacion' AND recurso_id = 4242 AND usuario_id = ?",
            usuario);
    assertThat(fila.get("accion")).isEqualTo("CONFIG_ALTA");
    assertThat(fila.get("actor_tipo")).isEqualTo("USUARIO");
    JsonNode d = json.readTree((String) fila.get("d"));
    assertThat(d.get("despues").get("nombre").asText()).isEqualTo("X");
  }

  @Test
  void edicionDeParametroAuditaConfigEdita() throws Exception {
    long usuario;
    try (DatabaseTestSupport db = new DatabaseTestSupport(dataSource)) {
      usuario = db.crearUsuario();
    }
    audit.auditarConfiguracion(
        AuditService.ACCION_CONFIG_EDITA,
        AuditService.RECURSO_PARAMETRO,
        null,
        usuario,
        Map.of("clave", "agenda.cierre_caja_hora", "version", 2));
    String accion =
        jdbc.queryForObject(
            "SELECT accion FROM auditoria_log WHERE recurso = 'parametro' AND usuario_id = ?",
            String.class,
            usuario);
    assertThat(accion).isEqualTo("CONFIG_EDITA");
  }

  @Test
  void rechazaAccionesQueNoSonDeConfiguracion() {
    assertThatThrownBy(
            () ->
                audit.auditarConfiguracion(
                    AuditService.ACCION_LOGIN, AuditService.RECURSO_HORARIO, 1L, 1L, Map.of()))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
