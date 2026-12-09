package com.globalodontologia.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.globalodontologia.api.SesionTestSupport.Sesion;
import com.globalodontologia.domain.Rol;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Tareas 7.1/7.3: altas concurrentes. NO es transaccional (cada request necesita su propia
 * transacción real); limpia los pacientes que crea (el log de auditoría es append-only y conserva
 * sus filas).
 */
@SpringBootTest
@AutoConfigureMockMvc
class PacienteConcurrenciaIntegrationTest {

  @Autowired private MockMvc mvc;
  @Autowired private ObjectMapper om;
  @Autowired private JdbcTemplate jdbc;

  private final List<String> claves = new ArrayList<>();

  @AfterEach
  void limpiar() {
    for (String clave : claves) {
      jdbc.update("DELETE FROM paciente WHERE clave_externa = ?", clave);
    }
  }

  private List<Integer> enParalelo(Sesion s, Map<String, Object> a, Map<String, Object> b)
      throws Exception {
    PacientesApi api = new PacientesApi(mvc, om);
    CountDownLatch salida = new CountDownLatch(1);
    ExecutorService pool = Executors.newFixedThreadPool(2);
    try {
      List<Future<Integer>> futuros = new ArrayList<>();
      for (Map<String, Object> cuerpo : List.of(a, b)) {
        Callable<Integer> tarea =
            () -> {
              salida.await();
              return api.post(s, cuerpo).andReturn().getResponse().getStatus();
            };
        futuros.add(pool.submit(tarea));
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

  private Sesion sesionPersistida() {
    // Usuario sembrado ya confirmado (los hilos del test no ven datos sin commit)
    return SesionTestSupport.sesionDeUsuarioExistente(jdbc, Rol.ADMIN);
  }

  @Test
  void dosAltasConElMismoDniYClavesDistintasUnaCreaYOtraEs409() throws Exception {
    Sesion s = sesionPersistida();
    String dni = PacientesApi.dniAleatorio();
    Map<String, Object> a = new LinkedHashMap<>(PacientesApi.nuevo());
    Map<String, Object> b = new LinkedHashMap<>(PacientesApi.nuevo());
    a.put("dni", dni);
    b.put("dni", dni);
    claves.add((String) a.get("clave_externa"));
    claves.add((String) b.get("clave_externa"));

    List<Integer> estados = enParalelo(s, a, b);

    assertThat(estados).containsExactlyInAnyOrder(201, 409);
    assertThat(
            jdbc.queryForObject(
                "SELECT count(*) FROM paciente WHERE clave_externa IN (?, ?)",
                Long.class,
                a.get("clave_externa"),
                b.get("clave_externa")))
        .isEqualTo(1);
  }

  @Test
  void dosRequestsConLaMismaClaveUnoCreaYOtroDevuelveDuplicado() throws Exception {
    Sesion s = sesionPersistida();
    Map<String, Object> cuerpo = PacientesApi.nuevo();
    claves.add((String) cuerpo.get("clave_externa"));

    List<Integer> estados = enParalelo(s, cuerpo, new LinkedHashMap<>(cuerpo));

    assertThat(estados).containsExactlyInAnyOrder(201, 200);
    assertThat(
            jdbc.queryForObject(
                "SELECT count(*) FROM paciente WHERE clave_externa = ?",
                Long.class,
                cuerpo.get("clave_externa")))
        .isEqualTo(1);
    Long pacienteId =
        jdbc.queryForObject(
            "SELECT id FROM paciente WHERE clave_externa = ?",
            Long.class,
            cuerpo.get("clave_externa"));
    assertThat(
            jdbc.queryForObject(
                "SELECT count(*) FROM auditoria_log WHERE accion = 'PACIENTE_ALTA'"
                    + " AND recurso_id = ?",
                Long.class,
                pacienteId))
        .isEqualTo(1);
  }
}
