package com.globalodontologia.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.globalodontologia.domain.Consentimiento;
import com.globalodontologia.domain.Paciente;
import com.globalodontologia.domain.PacienteRegistrado;
import com.globalodontologia.domain.PacienteResumen;
import com.globalodontologia.domain.Pagina;
import com.globalodontologia.infrastructure.persistence.PacienteRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/** Tarea 5.1: persistencia cifrada y búsqueda de pacientes (C-05 design D1–D3, D6). */
@SpringBootTest
@Transactional
class PacienteRepositoryIntegrationTest {

  @Autowired private PacienteRepository repo;
  @Autowired private JdbcTemplate jdbc;

  private static final Consentimiento SIN_CONSENTIMIENTO = new Consentimiento(false, null, null);

  private static String sufijo() {
    return UUID.randomUUID().toString().substring(0, 8).replace("-", "");
  }

  private static String dniUnico() {
    return String.valueOf(10_000_000 + (int) (Math.random() * 80_000_000));
  }

  private static Paciente paciente(String nombre, String apellido, String dni) {
    return Paciente.crear(
        nombre,
        apellido,
        dni,
        "11 5555-1234",
        "ana@example.com",
        LocalDate.of(1990, 5, 1),
        "OSDE",
        "AF-123",
        false);
  }

  private long insertar(String nombre, String apellido, String dni) {
    return repo.insertar(
        paciente(nombre, apellido, dni), "k-" + UUID.randomUUID(), SIN_CONSENTIMIENTO);
  }

  @Test
  void findByClaveExternaDevuelveElPacienteExistenteOVacio() {
    String clave = "k-" + UUID.randomUUID();
    long id = repo.insertar(paciente("Ana", "Pérez", null), clave, SIN_CONSENTIMIENTO);

    assertThat(repo.findByClaveExterna(clave))
        .get()
        .extracting(PacienteRegistrado::id)
        .isEqualTo(id);
    assertThat(repo.findByClaveExterna("no-existe-" + UUID.randomUUID())).isEmpty();
  }

  @Test
  void elInsertNoGuardaValoresEnClaroYFindByIdLosDevuelveEnClaro() {
    String dni = dniUnico();
    long id = insertar("Ana", "Pérez", dni);

    Map<String, Object> fila =
        jdbc.queryForMap(
            "SELECT dni, telefono, email, fecha_nacimiento, nro_afiliado, dni_hash,"
                + " apellido_busqueda, nombre_busqueda FROM paciente WHERE id = ?",
            id);
    assertThat(fila.get("dni")).asString().startsWith("v1:").doesNotContain(dni);
    assertThat(fila.get("telefono")).asString().startsWith("v1:").doesNotContain("5555");
    assertThat(fila.get("email")).asString().startsWith("v1:").doesNotContain("ana@example.com");
    assertThat(fila.get("fecha_nacimiento")).asString().startsWith("v1:").doesNotContain("1990");
    assertThat(fila.get("nro_afiliado")).asString().startsWith("v1:").doesNotContain("AF-123");
    assertThat(fila.get("dni_hash")).asString().matches("[0-9a-f]{64}");
    assertThat(fila.get("apellido_busqueda")).isEqualTo("perez");
    assertThat(fila.get("nombre_busqueda")).isEqualTo("ana");

    PacienteRegistrado leido = repo.findById(id).orElseThrow();
    assertThat(leido.datos().dni()).isEqualTo(dni);
    assertThat(leido.datos().telefono()).isEqualTo("11 5555-1234");
    assertThat(leido.datos().email()).isEqualTo("ana@example.com");
    assertThat(leido.datos().fechaNacimiento()).isEqualTo(LocalDate.of(1990, 5, 1));
    assertThat(leido.datos().nroAfiliado()).isEqualTo("AF-123");
    assertThat(leido.datos().apellido()).isEqualTo("Pérez");
    assertThat(leido.activo()).isTrue();
  }

  @Test
  void camposOpcionalesNulosSeGuardanNulos() {
    long id =
        repo.insertar(
            Paciente.crear("Ana", "Pérez", null, null, "a@b.co", null, null, null, false),
            "k-" + UUID.randomUUID(),
            SIN_CONSENTIMIENTO);
    PacienteRegistrado leido = repo.findById(id).orElseThrow();
    assertThat(leido.datos().dni()).isNull();
    assertThat(leido.datos().telefono()).isNull();
    assertThat(leido.datos().fechaNacimiento()).isNull();
    assertThat(jdbc.queryForObject("SELECT dni_hash FROM paciente WHERE id = ?", String.class, id))
        .isNull();
  }

  @Test
  void dniHashDuplicadoLanzaDuplicateKeySobreElIndiceDelDni() {
    String dni = dniUnico();
    insertar("Ana", "Pérez", dni);
    assertThatThrownBy(() -> insertar("Beto", "Gómez", dni))
        .isInstanceOf(DuplicateKeyException.class)
        .hasMessageContaining("uq_paciente_dni_hash");
  }

  @Test
  void claveExternaDuplicadaLanzaDuplicateKeySobreElIndiceDeLaClave() {
    String clave = "k-" + UUID.randomUUID();
    repo.insertar(paciente("Ana", "Pérez", null), clave, SIN_CONSENTIMIENTO);
    assertThatThrownBy(
            () -> repo.insertar(paciente("Beto", "Gómez", null), clave, SIN_CONSENTIMIENTO))
        .isInstanceOf(DuplicateKeyException.class)
        .hasMessageContaining("uq_paciente_clave_externa");
  }

  @Test
  void findByDniIncluyeInactivos() {
    String dni = dniUnico();
    long id = insertar("Ana", "Pérez", dni);
    jdbc.update("UPDATE paciente SET activo = FALSE, dado_de_baja_en = now() WHERE id = ?", id);

    PacienteRegistrado encontrado = repo.findByDni(dni).orElseThrow();
    assertThat(encontrado.id()).isEqualTo(id);
    assertThat(encontrado.activo()).isFalse();
    assertThat(repo.findByDni(dniUnico().equals(dni) ? "1" : "99999999")).isEmpty();
  }

  @Test
  void busquedaPorPrefijoSinAcentos() {
    String s = "zz" + sufijo();
    long perez = insertar("Ana", s + "Pérez", null);
    long peralta = insertar("Luis", s + "Peralta", null);
    insertar("Eva", s + "Gómez", null);

    Pagina<PacienteResumen> pagina = repo.buscar(s + "per", false, 0, 20);
    assertThat(pagina.contenido()).extracting(PacienteResumen::id).containsExactly(peralta, perez);
    assertThat(pagina.total()).isEqualTo(2);
    assertThat(repo.buscar((s + "PÉR").toUpperCase(), false, 0, 20).total()).isEqualTo(2);
  }

  @Test
  void busquedaPorNombreYPorDniExacto() {
    String s = "zz" + sufijo();
    String dni = dniUnico();
    long id = insertar(s + "Marcela", "Soto", dni);
    insertar(s + "Marta", "Soto", null);

    assertThat(repo.buscar(s + "marc", false, 0, 20).contenido())
        .extracting(PacienteResumen::id)
        .containsExactly(id);
    Pagina<PacienteResumen> porDni =
        repo.buscar(dni.substring(0, 2) + "." + dni.substring(2), false, 0, 20);
    assertThat(porDni.contenido()).extracting(PacienteResumen::id).contains(id);
    assertThat(porDni.contenido().get(0).dni()).isEqualTo(dni);
    assertThat(repo.buscar(dni.substring(0, 6), false, 0, 20).contenido())
        .extracting(PacienteResumen::id)
        .doesNotContain(id);
  }

  @Test
  void paginacionDevuelveTotalYPaginasDesdeCero() {
    String s = "zz" + sufijo();
    for (int i = 0; i < 25; i++) {
      insertar("N" + i, s + "Apellido", null);
    }
    Pagina<PacienteResumen> p1 = repo.buscar(s, false, 1, 10);
    assertThat(p1.contenido()).hasSize(10);
    assertThat(p1.total()).isEqualTo(25);
    assertThat(p1.pagina()).isEqualTo(1);
    assertThat(repo.buscar(s, false, 2, 10).contenido()).hasSize(5);
    List<Long> p0 =
        repo.buscar(s, false, 0, 10).contenido().stream().map(PacienteResumen::id).toList();
    assertThat(p0)
        .doesNotContainAnyElementsOf(p1.contenido().stream().map(PacienteResumen::id).toList());
  }

  @Test
  void inactivosSeExcluyenSalvoIncluirInactivos() {
    String s = "zz" + sufijo();
    long activo = insertar("Ana", s + "Lopez", null);
    long baja = insertar("Beto", s + "Lopez", null);
    jdbc.update("UPDATE paciente SET activo = FALSE WHERE id = ?", baja);

    assertThat(repo.buscar(s, false, 0, 20).contenido())
        .extracting(PacienteResumen::id)
        .containsExactly(activo);
    Pagina<PacienteResumen> todos = repo.buscar(s, true, 0, 20);
    assertThat(todos.contenido())
        .extracting(PacienteResumen::id)
        .containsExactlyInAnyOrder(activo, baja);
    assertThat(
            todos.contenido().stream()
                .filter(r -> r.id() == baja)
                .findFirst()
                .orElseThrow()
                .activo())
        .isFalse();
  }

  @Test
  void elTerminoNoInterpretaComodinesLike() {
    String s = "zz" + sufijo();
    insertar("Ana", s + "Lopez", null);
    assertThat(repo.buscar(s + "%", false, 0, 20).total()).isZero();
    assertThat(repo.buscar(s + "_opez", false, 0, 20).total()).isZero();
  }
}
