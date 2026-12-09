package com.globalodontologia.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.globalodontologia.api.SesionTestSupport.Sesion;
import com.globalodontologia.domain.Rol;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/**
 * C-10 task 3.4: creación concurrente. NO transaccional (cada request necesita su transacción
 * real). Crea y limpia sus propios datos; actúa con el admin sembrado ya confirmado (el log de
 * auditoría es append-only: conserva sus filas).
 */
@SpringBootTest
@AutoConfigureMockMvc
class TurnoConcurrenciaIntegrationTest {

  @Autowired private MockMvc mvc;
  @Autowired private ObjectMapper om;
  @Autowired private JdbcTemplate jdbc;

  private TurnosApi api;
  private Sesion actor;
  private long usuarioProf;
  private long prof;
  private long pres30;
  private long pac;

  @BeforeEach
  void preparar() {
    api = new TurnosApi(mvc, om);
    actor = SesionTestSupport.sesionDeUsuarioExistente(jdbc, Rol.ADMIN);
    usuarioProf =
        jdbc.queryForObject(
            "INSERT INTO usuario (email, password_hash, nombre, rol, activo)"
                + " VALUES (?, 'x', 'Concurrencia', 'ADMIN', TRUE) RETURNING id",
            Long.class,
            "conc-" + UUID.randomUUID() + "@globalodontologia.test");
    prof = TurnosApi.profesional(jdbc, new Sesion(usuarioProf, null));
    pres30 = TurnosApi.prestacion(jdbc, 30, true);
    pac = TurnosApi.paciente(jdbc);
  }

  @AfterEach
  void limpiar() {
    jdbc.update("DELETE FROM turno WHERE profesional_id = ?", prof);
    jdbc.update("DELETE FROM horario_profesional WHERE profesional_id = ?", prof);
    jdbc.update("DELETE FROM profesional WHERE id = ?", prof);
    jdbc.update("DELETE FROM usuario WHERE id = ?", usuarioProf);
    jdbc.update("DELETE FROM prestacion WHERE id = ?", pres30);
    jdbc.update("DELETE FROM paciente WHERE id = ?", pac);
  }

  private List<Integer> enParalelo(List<Map<String, Object>> cuerpos) throws Exception {
    CountDownLatch salida = new CountDownLatch(1);
    ExecutorService pool = Executors.newFixedThreadPool(cuerpos.size());
    try {
      List<Future<Integer>> futuros = new ArrayList<>();
      for (Map<String, Object> c : cuerpos) {
        futuros.add(
            pool.submit(
                () -> {
                  salida.await();
                  return api.post(actor, c).andReturn().getResponse().getStatus();
                }));
      }
      salida.countDown();
      List<Integer> estados = new ArrayList<>();
      for (Future<Integer> f : futuros) {
        estados.add(f.get());
      }
      return estados;
    } finally {
      pool.shutdownNow();
    }
  }

  private long activos() {
    return jdbc.queryForObject(
        "SELECT count(*) FROM turno WHERE profesional_id = ? AND estado = 'RESERVADO'",
        Long.class,
        prof);
  }

  @Test
  void dosRangosCruzadosDelMismoProfesionalUnoGanaYOtroEs409() throws Exception {
    List<Integer> estados =
        enParalelo(
            List.of(
                TurnosApi.cuerpo(pac, prof, pres30, TurnosApi.lunes("10:00:00")),
                TurnosApi.cuerpo(pac, prof, pres30, TurnosApi.lunes("10:15:00"))));
    assertThat(estados).containsExactlyInAnyOrder(201, 409);
    assertThat(activos()).isEqualTo(1);
  }

  @Test
  void variosHilosPorElMismoCupoCreanExactamenteUno() throws Exception {
    List<Map<String, Object>> cuerpos = new ArrayList<>();
    for (int i = 0; i < 6; i++) {
      cuerpos.add(TurnosApi.cuerpo(pac, prof, pres30, TurnosApi.lunes("11:00:00")));
    }
    List<Integer> estados = enParalelo(cuerpos);
    assertThat(estados.stream().filter(e -> e == 201).count()).isEqualTo(1);
    assertThat(estados.stream().filter(e -> e == 409).count()).isEqualTo(5);
    assertThat(activos()).isEqualTo(1);
  }

  @Test
  void dosRequestsConLaMismaClaveCreanUnoYElOtroEsDuplicado() throws Exception {
    Map<String, Object> c = TurnosApi.cuerpo(pac, prof, pres30, TurnosApi.lunes("12:00:00"));
    List<Integer> estados = enParalelo(List.of(c, c));
    assertThat(estados).containsExactlyInAnyOrder(201, 200);
    assertThat(activos()).isEqualTo(1);
  }
}
