package vn.hrmpig.identity.internal.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Re-reads the caller's access on every request (TASK-015): a locked account loses its session at
 * once (US-09 AC2), and role changes apply without logging in again.
 */
class AccountAccessFilter extends OncePerRequestFilter {

  private final RequestAccess access;

  AccountAccessFilter(RequestAccess access) {
    this.access = access;
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    access.refresh(request);
    chain.doFilter(request, response);
  }
}
