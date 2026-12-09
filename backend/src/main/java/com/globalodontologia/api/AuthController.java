package com.globalodontologia.api;

import com.globalodontologia.application.AuthService;
import com.globalodontologia.domain.UsuarioSesion;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Endpoints de autenticación del personal (spec auth-rbac).
 *
 * <p>El login abre la sesión del servidor (D1 — no JWT): construye el {@code Authentication} con el
 * principal {@link UsuarioSesion} y <b>guarda explícitamente</b> el contexto en el repositorio
 * compartido, porque con {@code requireExplicitSave} el filtro solo carga el contexto de la sesión
 * y nunca lo persiste por sí mismo.
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

  private final AuthService authService;
  private final SecurityContextRepository securityContextRepository;

  public AuthController(
      AuthService authService, SecurityContextRepository securityContextRepository) {
    this.authService = authService;
    this.securityContextRepository = securityContextRepository;
  }

  /**
   * {@code POST /api/auth/login}: autentica al personal y establece la sesión. Los fallos de
   * credenciales los convierte {@link ApiExceptionHandler} en 401 genérico (RN-33) y el rate limit
   * por IP + email en 429 (D4).
   */
  @PostMapping("/login")
  public LoginResponse login(
      @RequestBody LoginRequest request,
      HttpServletRequest httpRequest,
      HttpServletResponse httpResponse) {
    UsuarioSesion usuario =
        authService.login(request.email(), request.password(), httpRequest.getRemoteAddr());
    guardarSesion(usuario, httpRequest, httpResponse);
    return LoginResponse.desde(usuario);
  }

  /**
   * {@code POST /api/auth/change-password} (spec «Cambio obligatorio de contraseña», D6): valida la
   * contraseña nueva (400 si está vacía o bajo el mínimo), re-hashea con BCrypt, limpia el flag,
   * audita y refresca el principal de la sesión para desbloquear la barrera 428.
   */
  @PostMapping("/change-password")
  public LoginResponse cambiarPassword(
      @RequestBody CambioPasswordRequest request,
      Authentication authentication,
      HttpServletRequest httpRequest,
      HttpServletResponse httpResponse) {
    UsuarioSesion actual = (UsuarioSesion) authentication.getPrincipal();
    UsuarioSesion actualizado =
        authService.cambiarPassword(actual, request.password(), httpRequest.getRemoteAddr());
    guardarSesion(actualizado, httpRequest, httpResponse);
    return LoginResponse.desde(actualizado);
  }

  /**
   * {@code GET /api/auth/me} (spec «Usuario actual»): devuelve id, email, rol y {@code
   * debe_cambiar_password} del autenticado; sin sesión válida el filtro de seguridad responde 401
   * antes de llegar aquí.
   */
  @GetMapping("/me")
  public UsuarioActualResponse me(Authentication authentication) {
    UsuarioSesion usuario = (UsuarioSesion) authentication.getPrincipal();
    return UsuarioActualResponse.desde(usuario);
  }

  /**
   * {@code POST /api/auth/logout} (spec «Cierre de sesión»): invalida la sesión del servidor; toda
   * petición posterior con esa sesión recibe 401.
   */
  @PostMapping("/logout")
  public ResponseEntity<Void> logout(HttpServletRequest request) {
    SecurityContextHolder.clearContext();
    HttpSession session = request.getSession(false);
    if (session != null) {
      session.invalidate();
    }
    return ResponseEntity.ok().build();
  }

  /** Construye el {@code Authentication} y lo guarda en el repositorio compartido (D1). */
  private void guardarSesion(
      UsuarioSesion usuario, HttpServletRequest request, HttpServletResponse response) {
    SecurityContext contexto = SecurityContextHolder.createEmptyContext();
    contexto.setAuthentication(
        new UsernamePasswordAuthenticationToken(
            usuario, null, List.of(new SimpleGrantedAuthority(usuario.rol().autoridad()))));
    SecurityContextHolder.setContext(contexto);
    securityContextRepository.saveContext(contexto, request, response);
  }
}
