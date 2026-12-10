package vn.hrmpig.identity.internal.service;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.util.ArrayList;
import java.util.List;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import vn.hrmpig.identity.internal.config.RequestAccess;

/**
 * The refreshed authentication lives for this request only (it is not saved); the session keeps the
 * bare principal. An inactive account's session is invalidated, so it gets 401 from now on.
 */
@Component
class AccountAccessRefresher implements RequestAccess {

  private final AccessService access;

  AccountAccessRefresher(AccessService access) {
    this.access = access;
  }

  @Override
  public void refresh(HttpServletRequest request) {
    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
    if (auth == null || !(auth.getPrincipal() instanceof AuthenticatedAccount account)) {
      return;
    }
    if (!access.isActive(account.id())) {
      HttpSession session = request.getSession(false);
      if (session != null) {
        session.invalidate();
      }
      SecurityContextHolder.clearContext();
      return;
    }
    AccountAccess current = access.load(account.id());
    UsernamePasswordAuthenticationToken refreshed =
        UsernamePasswordAuthenticationToken.authenticated(account, null, authorities(current));
    refreshed.setDetails(current);
    SecurityContext context = SecurityContextHolder.createEmptyContext();
    context.setAuthentication(refreshed);
    SecurityContextHolder.setContext(context);
  }

  private static List<GrantedAuthority> authorities(AccountAccess current) {
    List<GrantedAuthority> granted = new ArrayList<>();
    if (current.systemAdmin()) {
      granted.add(new SimpleGrantedAuthority("ROLE_SYSTEM_ADMIN"));
    }
    current.authorities().forEach(a -> granted.add(new SimpleGrantedAuthority(a)));
    return granted;
  }
}
