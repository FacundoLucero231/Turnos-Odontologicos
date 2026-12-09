package com.globalodontologia.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Tarea 4.1 (spec pacientes, design D6): validación y normalización del dominio. */
class PacienteTest {

  private static Paciente crear(
      String nombre, String apellido, String dni, String telefono, String email, LocalDate nac) {
    return Paciente.crear(nombre, apellido, dni, telefono, email, nac, null, null, false);
  }

  private static List<String> camposInvalidos(Runnable accion) {
    try {
      accion.run();
    } catch (DatosPacienteInvalidosException e) {
      return e.getCampos();
    }
    return List.of();
  }

  @Test
  void altaValidaConTelefonoSolo() {
    Paciente p = crear("Ana", "Pérez", "30123456", "11 5555-1234", null, LocalDate.of(1990, 5, 1));
    assertThat(p.nombre()).isEqualTo("Ana");
    assertThat(p.dni()).isEqualTo("30123456");
  }

  @Test
  void altaValidaConEmailSolo() {
    Paciente p = crear("Ana", "Pérez", null, null, "ana@example.com", null);
    assertThat(p.email()).isEqualTo("ana@example.com");
    assertThat(p.dni()).isNull();
  }

  @Test
  void nombreYApellidoSonObligatorios() {
    assertThat(camposInvalidos(() -> crear(" ", "Pérez", null, "1155", null, null)))
        .containsExactly("nombre");
    assertThat(camposInvalidos(() -> crear("Ana", null, null, "1155", null, null)))
        .containsExactly("apellido");
  }

  @Test
  void seAcumulanTodosLosCamposInvalidos() {
    assertThat(camposInvalidos(() -> crear("", "", null, null, null, null)))
        .containsExactlyInAnyOrder("nombre", "apellido", "contacto");
  }

  @Test
  void exigeAlMenosTelefonoOEmail() {
    assertThat(camposInvalidos(() -> crear("Ana", "Pérez", null, null, null, null)))
        .containsExactly("contacto");
    assertThat(camposInvalidos(() -> crear("Ana", "Pérez", null, "  ", "  ", null)))
        .containsExactly("contacto");
  }

  @Test
  void emailInvalidoSeRechaza() {
    assertThat(camposInvalidos(() -> crear("Ana", "Pérez", null, null, "no-es-un-email", null)))
        .containsExactly("email");
    assertThat(camposInvalidos(() -> crear("Ana", "Pérez", null, "1155", "a@b", null)))
        .containsExactly("email");
  }

  @Test
  void fechaDeNacimientoFuturaSeRechaza() {
    assertThat(
            camposInvalidos(
                () -> crear("Ana", "Pérez", null, "1155", null, LocalDate.now().plusDays(1))))
        .containsExactly("fecha_nacimiento");
    assertThat(camposInvalidos(() -> crear("Ana", "Pérez", null, "1155", null, LocalDate.now())))
        .isEmpty();
  }

  @Test
  void dniConPuntosOEspaciosSeNormalizaASoloDigitos() {
    assertThat(crear("Ana", "Pérez", "30.123.456", "1155", null, null).dni()).isEqualTo("30123456");
    assertThat(crear("Ana", "Pérez", " 9 876 543 ", "1155", null, null).dni()).isEqualTo("9876543");
  }

  @Test
  void dniDeLongitudInvalidaSeRechaza() {
    assertThat(camposInvalidos(() -> crear("Ana", "Pérez", "123", "1155", null, null)))
        .containsExactly("dni");
    assertThat(camposInvalidos(() -> crear("Ana", "Pérez", "123456789", "1155", null, null)))
        .containsExactly("dni");
    assertThat(camposInvalidos(() -> crear("Ana", "Pérez", "abc", "1155", null, null)))
        .containsExactly("dni");
  }

  @Test
  void dniVacioSeTrataComoAusente() {
    assertThat(crear("Ana", "Pérez", "", "1155", null, null).dni()).isNull();
    assertThat(crear("Ana", "Pérez", "   ", "1155", null, null).dni()).isNull();
  }

  @Test
  void laExcepcionExponeLosCamposYNoLosValores() {
    assertThatThrownBy(() -> crear("", "Pérez", "123", "1155", null, null))
        .isInstanceOf(DatosPacienteInvalidosException.class)
        .satisfies(
            e ->
                assertThat(((DatosPacienteInvalidosException) e).getCampos())
                    .containsExactlyInAnyOrder("nombre", "dni"));
  }

  @Test
  void normalizacionDeBusquedaQuitaAcentosYMayusculas() {
    assertThat(TextoBusqueda.normalizar("Pérez")).isEqualTo("perez");
    assertThat(TextoBusqueda.normalizar("  ÑANDÚ Gómez ")).isEqualTo("nandu gomez");
    assertThat(TextoBusqueda.normalizar(null)).isEmpty();
  }
}
