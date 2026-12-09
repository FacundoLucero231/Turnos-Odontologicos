package com.globalodontologia.application;

import com.globalodontologia.domain.ClaveExternaRequeridaException;
import com.globalodontologia.domain.Consentimiento;
import com.globalodontologia.domain.ConsentimientoNoConfiguradoException;
import com.globalodontologia.domain.ConsentimientoVigente;
import com.globalodontologia.domain.DatosPacienteInvalidosException;
import com.globalodontologia.domain.DniDuplicadoException;
import com.globalodontologia.domain.Paciente;
import com.globalodontologia.domain.PacienteNoEncontradoException;
import com.globalodontologia.domain.PacienteRegistrado;
import com.globalodontologia.domain.PacienteResumen;
import com.globalodontologia.domain.Pagina;
import com.globalodontologia.domain.TextoBusqueda;
import com.globalodontologia.infrastructure.persistence.AuditService;
import com.globalodontologia.infrastructure.persistence.ConsentimientoRepository;
import com.globalodontologia.infrastructure.persistence.PacienteRepository;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Casos de uso de pacientes (C-05): alta idempotente por {@code clave_externa}, lectura, búsqueda,
 * rectificación, baja lógica y reactivación. Toda escritura audita en la misma transacción; toda
 * lectura de datos personales se audita antes de devolverlos (design D10). Reutilizable por C-13
 * para el alta mínima pública.
 */
@Service
public class PacienteService {

  /** Resultado del alta: {@code duplicado = true} si fue un reintento idempotente. */
  public record ResultadoAlta(PacienteRegistrado paciente, boolean duplicado) {}

  private static final String UQ_CLAVE = "uq_paciente_clave_externa";
  private static final String UQ_DNI = "uq_paciente_dni_hash";

  private final PacienteRepository repo;
  private final ConsentimientoRepository consentimientos;
  private final AuditService auditoria;
  private final PacientesProperties props;
  private final TransactionTemplate tx;
  private final TransactionTemplate txNueva;

  public PacienteService(
      PacienteRepository repo,
      ConsentimientoRepository consentimientos,
      AuditService auditoria,
      PacientesProperties props,
      PlatformTransactionManager tm) {
    this.repo = repo;
    this.consentimientos = consentimientos;
    this.auditoria = auditoria;
    this.props = props;
    this.tx = new TransactionTemplate(tm);
    this.txNueva = new TransactionTemplate(tm);
    this.txNueva.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
  }

  /** Alta idempotente (design D11). */
  public ResultadoAlta crear(
      Long usuarioId, String ip, String claveExterna, PacienteEntrada entrada) {
    if (claveExterna == null || claveExterna.isBlank()) {
      throw new ClaveExternaRequeridaException();
    }
    String clave = claveExterna.trim();
    try {
      return tx.execute(estado -> crearEnTransaccion(usuarioId, ip, clave, entrada));
    } catch (DuplicateKeyException e) {
      String mensaje = String.valueOf(e.getMessage());
      if (mensaje.contains(UQ_CLAVE)) {
        return txNueva.execute(
            estado -> {
              PacienteRegistrado existente = repo.findByClaveExterna(clave).orElseThrow();
              auditarLectura(existente.id(), usuarioId, ip);
              return new ResultadoAlta(existente, true);
            });
      }
      if (mensaje.contains(UQ_DNI)) {
        String dni = entrada.validar().dni();
        PacienteRegistrado dueno = txNueva.execute(estado -> repo.findByDni(dni).orElseThrow());
        throw new DniDuplicadoException(dueno.id(), dueno.activo());
      }
      throw e;
    }
  }

  private ResultadoAlta crearEnTransaccion(
      Long usuarioId, String ip, String clave, PacienteEntrada entrada) {
    PacienteRegistrado previo = repo.findByClaveExterna(clave).orElse(null);
    if (previo != null) {
      auditarLectura(previo.id(), usuarioId, ip);
      return new ResultadoAlta(previo, true);
    }
    Paciente datos = entrada.validar();
    Consentimiento consentimiento =
        datos.consentimientoDatos() ? otorgar() : new Consentimiento(false, null, null);
    verificarDniLibre(datos.dni(), null);
    long id = repo.insertar(datos, clave, consentimiento);

    Map<String, Object> detalle = new LinkedHashMap<>();
    detalle.put("campos", camposInformados(datos));
    if (consentimiento.otorgado()) {
      detalle.put("consentimiento", cambioConsentimiento(false, consentimiento));
    }
    auditoria.auditarPaciente(AuditService.ACCION_PACIENTE_ALTA, id, usuarioId, ip, detalle);
    return new ResultadoAlta(repo.findById(id).orElseThrow(), false);
  }

  /** Detalle de un paciente; audita {@code PACIENTE_LEE}. */
  public PacienteRegistrado obtener(Long usuarioId, String ip, long id) {
    return tx.execute(
        estado -> {
          PacienteRegistrado p =
              repo.findById(id).orElseThrow(() -> new PacienteNoEncontradoException(id));
          auditarLectura(id, usuarioId, ip);
          return p;
        });
  }

  /** Búsqueda paginada; audita {@code PACIENTE_BUSCA} sin el término. */
  public Pagina<PacienteResumen> buscar(
      Long usuarioId,
      String ip,
      String termino,
      boolean incluirInactivos,
      int pagina,
      Integer tamano) {
    List<String> invalidos = new ArrayList<>();
    if (pagina < 0) {
      invalidos.add("pagina");
    }
    if (tamano != null && tamano < 0) {
      invalidos.add("tamano");
    }
    if (!invalidos.isEmpty()) {
      throw new DatosPacienteInvalidosException(invalidos);
    }
    int maximo = props.getBusqueda().getTamanoMaximo();
    int efectivo =
        (tamano == null || tamano == 0) ? props.getBusqueda().getTamanoDefecto() : tamano;
    int acotado = Math.min(efectivo, maximo);
    return tx.execute(
        estado -> {
          Pagina<PacienteResumen> resultado =
              repo.buscar(termino, incluirInactivos, pagina, acotado);
          Map<String, Object> detalle = new LinkedHashMap<>();
          detalle.put("resultados", resultado.total());
          detalle.put("tipo", TextoBusqueda.comoDni(termino) != null ? "DNI" : "TEXTO");
          detalle.put("pagina", pagina);
          auditoria.auditarPaciente(
              AuditService.ACCION_PACIENTE_BUSCA, null, usuarioId, ip, detalle);
          return resultado;
        });
  }

  /** Rectificación (PUT): ignora el estado de baja; audita los campos modificados. */
  public PacienteRegistrado actualizar(
      Long usuarioId, String ip, long id, PacienteEntrada entrada) {
    return tx.execute(
        estado -> {
          PacienteRegistrado actual =
              repo.findById(id).orElseThrow(() -> new PacienteNoEncontradoException(id));
          Paciente nuevo = entrada.validar();
          verificarDniLibre(nuevo.dni(), id);

          Consentimiento antes = actual.consentimiento();
          Consentimiento despues = antes;
          if (nuevo.consentimientoDatos() && !antes.otorgado()) {
            despues = otorgar();
          } else if (!nuevo.consentimientoDatos() && antes.otorgado()) {
            despues = new Consentimiento(false, null, OffsetDateTime.now());
          }

          Map<String, Object> detalle = new LinkedHashMap<>();
          detalle.put("campos", camposModificados(actual.datos(), nuevo));
          if (despues.otorgado() != antes.otorgado()) {
            detalle.put("consentimiento", cambioConsentimiento(antes.otorgado(), despues));
          }
          repo.actualizar(id, nuevo, despues);
          auditoria.auditarPaciente(AuditService.ACCION_PACIENTE_EDITA, id, usuarioId, ip, detalle);
          return repo.findById(id).orElseThrow();
        });
  }

  /** Baja lógica idempotente (design D8). */
  public void darDeBaja(Long usuarioId, String ip, long id) {
    tx.executeWithoutResult(
        estado -> {
          PacienteRegistrado p =
              repo.findById(id).orElseThrow(() -> new PacienteNoEncontradoException(id));
          if (p.activo()) {
            repo.marcarBaja(id);
            auditoria.auditarPaciente(
                AuditService.ACCION_PACIENTE_BAJA, id, usuarioId, ip, cambioActivo(true, false));
          }
        });
  }

  /** Reactivación idempotente (design D13). */
  public PacienteRegistrado reactivar(Long usuarioId, String ip, long id) {
    return tx.execute(
        estado -> {
          PacienteRegistrado p =
              repo.findById(id).orElseThrow(() -> new PacienteNoEncontradoException(id));
          if (p.activo()) {
            return p;
          }
          repo.reactivar(id);
          auditoria.auditarPaciente(
              AuditService.ACCION_PACIENTE_REACTIVA, id, usuarioId, ip, cambioActivo(false, true));
          return repo.findById(id).orElseThrow();
        });
  }

  /** Texto de consentimiento vigente (409 si no hay uno cargado). */
  public ConsentimientoVigente consentimientoVigente() {
    return consentimientos.vigente().orElseThrow(ConsentimientoNoConfiguradoException::new);
  }

  private Consentimiento otorgar() {
    ConsentimientoVigente vigente = consentimientoVigente();
    return new Consentimiento(true, vigente.version(), OffsetDateTime.now());
  }

  private void verificarDniLibre(String dni, Long idPropio) {
    if (dni == null) {
      return;
    }
    repo.findByDni(dni)
        .filter(p -> idPropio == null || p.id() != idPropio)
        .ifPresent(
            p -> {
              throw new DniDuplicadoException(p.id(), p.activo());
            });
  }

  private void auditarLectura(long id, Long usuarioId, String ip) {
    auditoria.auditarPaciente(AuditService.ACCION_PACIENTE_LEE, id, usuarioId, ip, null);
  }

  private static Map<String, Object> cambioActivo(boolean antes, boolean despues) {
    Map<String, Object> cambio = new LinkedHashMap<>();
    cambio.put("antes", antes);
    cambio.put("despues", despues);
    return Map.of("activo", cambio);
  }

  private static Map<String, Object> cambioConsentimiento(boolean antes, Consentimiento despues) {
    Map<String, Object> cambio = new LinkedHashMap<>();
    cambio.put("antes", antes);
    cambio.put("despues", despues.otorgado());
    if (despues.version() != null) {
      cambio.put("version", despues.version());
    }
    return cambio;
  }

  private static List<String> camposInformados(Paciente p) {
    List<String> campos = new ArrayList<>();
    agregarSi(campos, "nombre", p.nombre());
    agregarSi(campos, "apellido", p.apellido());
    agregarSi(campos, "dni", p.dni());
    agregarSi(campos, "telefono", p.telefono());
    agregarSi(campos, "email", p.email());
    agregarSi(campos, "fecha_nacimiento", p.fechaNacimiento());
    agregarSi(campos, "obra_social", p.obraSocial());
    agregarSi(campos, "nro_afiliado", p.nroAfiliado());
    return campos;
  }

  private static List<String> camposModificados(Paciente a, Paciente b) {
    List<String> campos = new ArrayList<>();
    agregarSiCambia(campos, "nombre", a.nombre(), b.nombre());
    agregarSiCambia(campos, "apellido", a.apellido(), b.apellido());
    agregarSiCambia(campos, "dni", a.dni(), b.dni());
    agregarSiCambia(campos, "telefono", a.telefono(), b.telefono());
    agregarSiCambia(campos, "email", a.email(), b.email());
    agregarSiCambia(campos, "fecha_nacimiento", a.fechaNacimiento(), b.fechaNacimiento());
    agregarSiCambia(campos, "obra_social", a.obraSocial(), b.obraSocial());
    agregarSiCambia(campos, "nro_afiliado", a.nroAfiliado(), b.nroAfiliado());
    return campos;
  }

  private static void agregarSi(List<String> campos, String nombre, Object valor) {
    if (valor != null) {
      campos.add(nombre);
    }
  }

  private static void agregarSiCambia(List<String> campos, String nombre, Object a, Object b) {
    if (!Objects.equals(a, b)) {
      campos.add(nombre);
    }
  }
}
