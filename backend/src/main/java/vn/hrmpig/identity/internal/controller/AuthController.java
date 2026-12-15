package vn.hrmpig.identity.internal.controller;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import java.time.Duration;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.hrmpig.identity.internal.dto.ActivateRequest;
import vn.hrmpig.identity.internal.dto.ChangePasswordRequest;
import vn.hrmpig.identity.internal.dto.CompanyPermissionsDto;
import vn.hrmpig.identity.internal.dto.LoginRequest;
import vn.hrmpig.identity.internal.dto.MeResponse;
import vn.hrmpig.identity.internal.dto.SessionResponse;
import vn.hrmpig.identity.internal.service.AccountAccess;
import vn.hrmpig.identity.internal.service.AccountSessions;
import vn.hrmpig.identity.internal.service.ActivationService;
import vn.hrmpig.identity.internal.service.AuthenticatedAccount;
import vn.hrmpig.identity.internal.service.DeviceRecognizer;
import vn.hrmpig.identity.internal.service.LoginService;
import vn.hrmpig.identity.internal.service.PasswordService;

/** Session login for the web app (ADR-0004); contract in docs/api/openapi.yaml (tag identity). */
@RestController
@RequestMapping("/api/v1/auth")
class AuthController {

  /** Cookie that marks a browser the account signed in from (TASK-023 Q9). */
  static final String DEVICE_COOKIE = "HRM_DEVICE";

  private static final Duration DEVICE_COOKIE_AGE = Duration.ofDays(365);

  private final LoginService loginService;
  private final SecurityContextRepository contextRepository;
  private final ActivationService activation;
  private final PasswordService passwords;
  private final AccountSessions sessions;
  private final DeviceRecognizer devices;
  private final boolean secureCookies;

  @SuppressWarnings("PMD.ExcessiveParameterList")
  AuthController(
      LoginService loginService,
      SecurityContextRepository contextRepository,
      ActivationService activation,
      PasswordService passwords,
      AccountSessions sessions,
      DeviceRecognizer devices,
      @Value("${server.servlet.session.cookie.secure:true}") boolean secureCookies) {
    this.loginService = loginService;
    this.contextRepository = contextRepository;
    this.activation = activation;
    this.passwords = passwords;
    this.sessions = sessions;
    this.devices = devices;
    this.secureCookies = secureCookies;
  }

  /** Issues the {@code XSRF-TOKEN} cookie the SPA echoes in {@code X-XSRF-TOKEN}. */
  @GetMapping("/csrf")
  ResponseEntity<Void> csrf(CsrfToken token) {
    token.getToken(); // loading the deferred token writes the cookie
    return ResponseEntity.noContent().build();
  }

  @PostMapping("/login")
  ResponseEntity<Void> login(
      @Valid @RequestBody LoginRequest body,
      HttpServletRequest request,
      HttpServletResponse response) {
    AuthenticatedAccount account = loginService.login(body.email(), body.password());
    if (request.getSession(false) != null) {
      request.changeSessionId(); // no session fixation (ADR-0013)
    }
    SecurityContext context = SecurityContextHolder.createEmptyContext();
    context.setAuthentication(
        UsernamePasswordAuthenticationToken.authenticated(account, null, authorities(account)));
    SecurityContextHolder.setContext(context);
    contextRepository.saveContext(context, request, response);
    sessions.register(request, account.id());
    devices
        .signedIn(
            account.id(),
            deviceToken(request),
            request.getRemoteAddr(),
            request.getHeader(HttpHeaders.USER_AGENT))
        .ifPresent(token ->
            response.addHeader(
                HttpHeaders.SET_COOKIE,
                ResponseCookie.from(DEVICE_COOKIE, token)
                    .httpOnly(true)
                    .secure(secureCookies)
                    .sameSite("Lax")
                    .path("/api/v1/auth")
                    .maxAge(DEVICE_COOKIE_AGE)
                    .build()
                    .toString()));
    return ResponseEntity.noContent().build();
  }

  private static String deviceToken(HttpServletRequest request) {
    Cookie[] cookies = request.getCookies();
    return cookies == null
        ? null
        : Arrays.stream(cookies)
            .filter(c -> DEVICE_COOKIE.equals(c.getName()))
            .map(Cookie::getValue)
            .findFirst()
            .orElse(null);
  }

  /** Accepts an invitation (US-09 AC1); public, the token is the credential. */
  @PostMapping("/activate")
  ResponseEntity<Void> activate(@Valid @RequestBody ActivateRequest body) {
    activation.activate(body.token(), body.password());
    return ResponseEntity.noContent().build();
  }

  /**
   * Changes the password of the signed-in account (US-49 AC1, AC2): this session gets a new id and
   * every other session of the account ends.
   */
  @PostMapping("/password")
  ResponseEntity<Void> changePassword(
      @Valid @RequestBody ChangePasswordRequest body,
      Authentication authentication,
      HttpServletRequest request) {
    AuthenticatedAccount account = (AuthenticatedAccount) authentication.getPrincipal();
    passwords.change(account.id(), body.currentPassword(), body.newPassword());
    // end the others first: Spring Session stores the new id only when this request completes
    sessions.endOthers(account.id(), request.getSession().getId());
    request.changeSessionId();
    return ResponseEntity.noContent().build();
  }

  /** Open sessions of the signed-in account (US-49 AC4, BR-40). */
  @GetMapping("/sessions")
  List<SessionResponse> sessions(Authentication authentication, HttpServletRequest request) {
    AuthenticatedAccount account = (AuthenticatedAccount) authentication.getPrincipal();
    HttpSession current = request.getSession(false);
    return sessions.list(account.id(), current == null ? null : current.getId());
  }

  /** Ends one session of the signed-in account (US-49 AC4). */
  @DeleteMapping("/sessions/{handle}")
  ResponseEntity<Void> endSession(@PathVariable String handle, Authentication authentication) {
    AuthenticatedAccount account = (AuthenticatedAccount) authentication.getPrincipal();
    sessions.end(account.id(), handle);
    return ResponseEntity.noContent().build();
  }

  @PostMapping("/logout")
  ResponseEntity<Void> logout(HttpServletRequest request) {
    HttpSession session = request.getSession(false);
    if (session != null) {
      session.invalidate();
    }
    SecurityContextHolder.clearContext();
    return ResponseEntity.noContent().build();
  }

  @GetMapping("/me")
  MeResponse me(Authentication authentication) {
    AuthenticatedAccount account = (AuthenticatedAccount) authentication.getPrincipal();
    AccountAccess access =
        authentication.getDetails() instanceof AccountAccess current
            ? current
            : AccountAccess.inactive(account.id());
    List<String> permissions = access.authorities().stream().sorted().toList();
    List<CompanyPermissionsDto> companies =
        access.companyAuthorities().entrySet().stream()
            .map(
                e -> new CompanyPermissionsDto(e.getKey(), e.getValue().stream().sorted().toList()))
            .sorted(Comparator.comparing(c -> c.companyId().toString()))
            .toList();
    return new MeResponse(
        account.id(),
        account.email(),
        account.systemAdmin(),
        permissions,
        companies,
        access.scope());
  }

  private static List<GrantedAuthority> authorities(AuthenticatedAccount account) {
    return account.systemAdmin()
        ? List.of(new SimpleGrantedAuthority("ROLE_SYSTEM_ADMIN"))
        : List.of();
  }
}
