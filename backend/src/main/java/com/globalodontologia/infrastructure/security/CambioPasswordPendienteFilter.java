package com.globalodontologia.infrastructure.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.globalodontologia.domain.UsuarioSesion;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Barrera de cambio obligatorio de contraseña (spec auth-rbac «Cambio obligatorio de contraseña»,
 * design D6): después de autenticar y antes de la lógica de negocio, si la sesión tiene {@code
 * debe_cambiar_password = true} responde <b>HTTP 428</b> con ProblemDetail {@code codigo =
 * CAMBIO_PASSWORD_PENDIENTE}.
 *
 * <p><b>Por qué 428:</b> 401/403 significarían «sin sesión/sin permiso» y dispararían la
 * redirección a login del frontend; 428 distingue «tu sesión es válida pero falta este paso».
 *
 * <p>Corre después de la cadena de seguridad de Spring (la autenticación ya está cargada) y solo
 * aplica a rutas de la API: {@code POST /api/auth/login} y el propio endpoint de cambio quedan
 * exentos (D6). Como escribe el ProblemDetail fuera de {@code DispatcherServlet}, lo serializa con
 * el mismo {@code ObjectMapper} (con el mixin de ProblemDetail) que usan los convertidores HTTP,
 * garantizando el mismo formato que los errores de {@code ApiExceptionHandler} (D7).
 */
@Component
@Order(Ordered.LOWEST_PRECEDENCE - 2)
public class CambioPasswordPendienteFilter extends OncePerRequestFilter {

  /** Exentas de la barrera (D6). */
  private static final String LOGIN_PATH = "/api/auth/login";

  private static final String CAMBIO_PASSWORD_PATH = "/api/auth/change-password";

  private final ObjectMapper objectMapper;

  public CambioPasswordPendienteFilter(ObjectMapper objectMapper) {
    this.objectMapper = objectMapper;
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
      throws ServletException, IOException {
    Authentication autenticacion = SecurityContextHolder.getContext().getAuthentication();
    if (autenticacion != null
        && autenticacion.getPrincipal() instanceof UsuarioSesion usuario
        && usuario.debeCambiarPassword()
        && !exenta(request)) {
      responderCambioPendiente(request, response);
      return;
    }
    filterChain.doFilter(request, response);
  }

  private boolean exenta(HttpServletRequest request) {
    String uri = request.getRequestURI();
    return LOGIN_PATH.equals(uri) || CAMBIO_PASSWORD_PATH.equals(uri);
  }

  private void responderCambioPendiente(HttpServletRequest request, HttpServletResponse response)
      throws IOException {
    ProblemDetail problema =
        ProblemDetail.forStatusAndDetail(
            HttpStatus.PRECONDITION_REQUIRED, "Debe cambiar la contraseña antes de continuar.");
    problema.setTitle("Cambio de contraseña pendiente");
    problema.setProperty("codigo", "CAMBIO_PASSWORD_PENDIENTE");
    problema.setProperty("instance", request.getRequestURI());
    response.setStatus(HttpStatus.PRECONDITION_REQUIRED.value());
    response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
    response.getWriter().write(objectMapper.writeValueAsString(problema));
  }
}
