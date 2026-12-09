package com.globalodontologia.infrastructure.security;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.globalodontologia.domain.UsuarioSesion;
import com.globalodontologia.infrastructure.persistence.AuditoriaAuthRepository;
import com.globalodontologia.infrastructure.security.MatrizPermisos.Accion;
import com.globalodontologia.infrastructure.security.MatrizPermisos.Actor;
import com.globalodontologia.infrastructure.security.MatrizPermisos.Recurso;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Filtro único de autorización rol→permisos (spec auth-rbac «Autorización rol→permisos con
 * denegación por defecto», design D3): consume la {@link MatrizPermisos} (contrato de la matriz KB)
 * y responde <b>403</b> ProblemDetail {@code codigo = ACCESO_DENEGADO} ante recurso/acción fuera de
 * la matriz o rol de sesión no soportado, <b>antes</b> de que el dispatcher ejecute la operación
 * (RN-30, denegación por defecto).
 *
 * <ul>
 *   <li>Corre después de la cadena de seguridad (sesión ya autenticada) y después de la barrera 428
 *       (D6): con el cambio pendiente manda el 428.
 *   <li>Allowlist explícita (D3): {@code /api/auth/**}, {@code /api/health} y {@code /error} no son
 *       recursos de negocio; las rutas públicas de reserva se exentarán en C-10/C-12.
 *   <li>Ruta {@code /api/**} sin recurso mapeado ⇒ denegado (nunca asume permiso).
 * </ul>
 */
@Component
@Order(Ordered.LOWEST_PRECEDENCE - 1)
public class AutorizacionRbacFilter extends OncePerRequestFilter {

  /** Rutas exentas de RBAC (D3). */
  private static final Set<String> RUTAS_EXENTAS = Set.of("/api/health", "/error");

  private static final String PREFIJO_AUTH = "/api/auth/";

  /**
   * Prefijo de API → recurso de la matriz, según la superficie prevista en {@code
   * knowledge-base/02_descripcion_general.md §API REST}. Las rutas sin fila en la matriz (p. ej.
   * {@code /api/pacientes} o {@code /api/recordatorios}) quedan denegadas por defecto hasta que la
   * KB las declare.
   */
  private static final Map<String, Recurso> RECURSOS_POR_PREFIJO =
      Map.ofEntries(
          Map.entry("/api/turnos", Recurso.TURNO),
          // C-10 D2: los bloqueos cuelgan del recurso Turno; el servicio los estrecha a ADMIN
          Map.entry("/api/bloqueos", Recurso.TURNO),
          Map.entry("/api/reservas", Recurso.RESERVA_ONLINE),
          Map.entry("/api/fichas", Recurso.FICHA_CLINICA),
          Map.entry("/api/presupuestos", Recurso.PRESUPUESTO),
          Map.entry("/api/caja", Recurso.MOVIMIENTO_CAJA),
          Map.entry("/api/facturacion", Recurso.FACTURACION_ARCA),
          Map.entry("/api/usuarios", Recurso.USUARIO),
          Map.entry("/api/reportes", Recurso.REPORTES),
          Map.entry("/api/auditoria", Recurso.AUDITORIA),
          Map.entry("/api/configuracion", Recurso.CONFIGURACION),
          // C-06 D3: superficie de configuración de la agenda (escritura solo ADMIN)
          Map.entry("/api/prestaciones", Recurso.CONFIGURACION),
          Map.entry("/api/horarios", Recurso.CONFIGURACION),
          Map.entry("/api/parametros", Recurso.CONFIGURACION));

  /**
   * C-06 D3 (decisión 2026-12-06): la lectura del catálogo de prestaciones se ampara en TURNO (R
   * para ADMIN y ASISTENTE, US-002/RN-02); toda escritura sigue en CONFIGURACION.
   */
  private static final Map<String, Recurso> RECURSO_LECTURA_POR_PREFIJO =
      Map.of("/api/prestaciones", Recurso.TURNO);

  private final ObjectMapper objectMapper;
  private final AuditoriaAuthRepository auditoria;

  public AutorizacionRbacFilter(ObjectMapper objectMapper, AuditoriaAuthRepository auditoria) {
    this.objectMapper = objectMapper;
    this.auditoria = auditoria;
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
      throws ServletException, IOException {
    String uri = request.getRequestURI();
    if (!uri.startsWith("/api/") || exenta(uri)) {
      filterChain.doFilter(request, response);
      return;
    }

    Recurso recurso = recursoDe(uri, request.getMethod());
    Accion accion = accionDe(request.getMethod());
    if (esReactivacionDePaciente(uri, request.getMethod())) {
      // C-05 D13: reactivar es un POST pero exige el mismo privilegio que la baja (ELIMINAR)
      accion = Accion.ELIMINAR;
    }
    boolean permitido = recurso != null && accion != null && algunRolPermite(recurso, accion);

    if (!permitido) {
      auditarDenegacion(recurso, request);
      responder403(request, response);
      return;
    }
    filterChain.doFilter(request, response);
  }

  /**
   * RN-30 / D3: todo 403 deja fila del intento con recurso, actor y ruta (spec «Intento denegado
   * sobre recurso sensible»).
   */
  private void auditarDenegacion(Recurso recurso, HttpServletRequest request) {
    Long usuarioId = null;
    String email = null;
    Authentication autenticacion = SecurityContextHolder.getContext().getAuthentication();
    if (autenticacion != null && autenticacion.getPrincipal() instanceof UsuarioSesion usuario) {
      usuarioId = usuario.id();
      email = usuario.email();
    }
    auditoria.registrarAccesoDenegado(
        recurso != null ? recurso.name() : "DESCONOCIDO",
        usuarioId,
        email,
        request.getRemoteAddr(),
        request.getRequestURI());
  }

  private boolean exenta(String uri) {
    return RUTAS_EXENTAS.contains(uri) || uri.startsWith(PREFIJO_AUTH);
  }

  /** Prefijo exacto o subrecurso ({@code /api/caja/cierre} ⇒ MOVIMIENTO_CAJA). */
  private Recurso recursoDe(String uri, String metodo) {
    if (esPacientes(uri)) {
      return Recurso.PACIENTE;
    }
    for (Map.Entry<String, Recurso> entrada : RECURSOS_POR_PREFIJO.entrySet()) {
      String prefijo = entrada.getKey();
      if (uri.equals(prefijo) || uri.startsWith(prefijo + "/")) {
        if ("GET".equals(metodo) && RECURSO_LECTURA_POR_PREFIJO.containsKey(prefijo)) {
          return RECURSO_LECTURA_POR_PREFIJO.get(prefijo);
        }
        return entrada.getValue();
      }
    }
    return null;
  }

  /** C-05 D7: {@code /api/pacientes} y subrutas resuelven el recurso PACIENTE. */
  private static boolean esPacientes(String uri) {
    return uri.equals("/api/pacientes") || uri.startsWith("/api/pacientes/");
  }

  /** C-05 D13: {@code POST /api/pacientes/{id}/reactivar}. */
  private static boolean esReactivacionDePaciente(String uri, String metodo) {
    return "POST".equals(metodo) && uri.matches("/api/pacientes/\\d+/reactivar");
  }

  private static Accion accionDe(String metodo) {
    return switch (metodo) {
      case "GET" -> Accion.LEER;
      case "POST" -> Accion.CREAR;
      case "PUT", "PATCH" -> Accion.MODIFICAR;
      case "DELETE" -> Accion.ELIMINAR;
      default -> null;
    };
  }

  /** Si ninguna autoridad de la sesión tiene la celda permitida, se deniega (RN-30). */
  private boolean algunRolPermite(Recurso recurso, Accion accion) {
    Authentication autenticacion = SecurityContextHolder.getContext().getAuthentication();
    if (autenticacion == null) {
      return false;
    }
    for (GrantedAuthority autoridad : autenticacion.getAuthorities()) {
      Optional<Actor> actor = MatrizPermisos.actorPorAutoridad(autoridad.getAuthority());
      if (actor.isPresent() && MatrizPermisos.permite(actor.get(), recurso, accion)) {
        return true;
      }
    }
    return false;
  }

  private void responder403(HttpServletRequest request, HttpServletResponse response)
      throws IOException {
    ProblemDetail problema =
        ProblemDetail.forStatusAndDetail(
            HttpStatus.FORBIDDEN, "No tiene permisos para realizar esta operación.");
    problema.setTitle("Acceso denegado");
    problema.setProperty("codigo", "ACCESO_DENEGADO");
    problema.setProperty("instance", request.getRequestURI());
    response.setStatus(HttpStatus.FORBIDDEN.value());
    response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
    response.getWriter().write(serializar(problema));
  }

  private String serializar(ProblemDetail problema) {
    try {
      return objectMapper.writeValueAsString(problema);
    } catch (JsonProcessingException e) {
      throw new IllegalStateException("No se pudo serializar el ProblemDetail de autorización", e);
    }
  }
}
