package vn.hrmpig.identity.internal.service;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.Session;
import org.springframework.stereotype.Service;
import vn.hrmpig.identity.internal.dto.SessionResponse;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;

/**
 * The open sessions of an account (BR-40): Spring Session's indexed Redis store finds them by
 * account id, which {@link #register} puts in the principal-name index at sign-in. Outside this
 * class a session is only known by its handle (SHA-256 of the id), never by the id itself.
 */
@Service
public class AccountSessions {

  /** Session attribute: address the session signed in from. */
  static final String IP = "hrm.ip";

  /** Session attribute: User-Agent at sign-in (cut to 512 characters). */
  static final String USER_AGENT = "hrm.userAgent";

  private static final Logger log = LoggerFactory.getLogger(AccountSessions.class);
  private static final int HANDLE_LENGTH = 32;
  private static final int MAX_USER_AGENT = 512;

  private final FindByIndexNameSessionRepository<? extends Session> sessions;

  /** Wires the indexed session store. */
  public AccountSessions(FindByIndexNameSessionRepository<? extends Session> sessions) {
    this.sessions = sessions;
  }

  /** Marks the session of this request as belonging to the account, with its IP and browser. */
  public void register(HttpServletRequest request, UUID accountId) {
    HttpSession session = request.getSession();
    session.setAttribute(
        FindByIndexNameSessionRepository.PRINCIPAL_NAME_INDEX_NAME, accountId.toString());
    session.setAttribute(IP, request.getRemoteAddr());
    String userAgent = request.getHeader("User-Agent");
    session.setAttribute(
        USER_AGENT,
        userAgent == null
            ? ""
            : userAgent.substring(0, Math.min(userAgent.length(), MAX_USER_AGENT)));
  }

  /** Sessions of the account, newest first; {@code currentId} is flagged as current. */
  public List<SessionResponse> list(UUID accountId, String currentId) {
    return find(accountId).values().stream()
        .map(s -> toResponse(s, currentId))
        .sorted(Comparator.comparing(SessionResponse::createdAt).reversed())
        .toList();
  }

  /** Ends the session with this handle; 404 when the account has none. */
  public void end(UUID accountId, String handle) {
    String id =
        find(accountId).keySet().stream()
            .filter(sessionId -> handle(sessionId).equals(handle))
            .findFirst()
            .orElseThrow(
                () -> new BusinessException(CommonErrorCode.NOT_FOUND, "Session not found"));
    sessions.deleteById(id);
    log.info("session ended accountId={}", accountId);
  }

  /** Ends every session of the account except {@code keepId} (after a password change). */
  public void endOthers(UUID accountId, String keepId) {
    find(accountId).keySet().stream()
        .filter(id -> !id.equals(keepId))
        .forEach(sessions::deleteById);
  }

  /** Ends every session of the account. */
  public void endAll(UUID accountId) {
    find(accountId).keySet().forEach(sessions::deleteById);
    log.info("all sessions ended accountId={}", accountId);
  }

  private Map<String, ? extends Session> find(UUID accountId) {
    return sessions.findByPrincipalName(accountId.toString());
  }

  private static SessionResponse toResponse(Session session, String currentId) {
    UserAgents.Described ua = UserAgents.describe(session.getAttribute(USER_AGENT));
    return new SessionResponse(
        handle(session.getId()),
        ua.browser(),
        ua.os(),
        session.getAttributeOrDefault(IP, ""),
        session.getCreationTime(),
        session.getLastAccessedTime(),
        session.getId().equals(currentId));
  }

  /** First 32 hex characters of the SHA-256 of the session id. */
  static String handle(String sessionId) {
    try {
      byte[] digest =
          MessageDigest.getInstance("SHA-256").digest(sessionId.getBytes(StandardCharsets.UTF_8));
      return java.util.HexFormat.of().formatHex(digest).substring(0, HANDLE_LENGTH);
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("SHA-256 missing", e);
    }
  }
}
