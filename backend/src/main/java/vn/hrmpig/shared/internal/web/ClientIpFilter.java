package vn.hrmpig.shared.internal.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import vn.hrmpig.shared.web.ClientIp;

/** Captures {@code request.getRemoteAddr()} into {@link ClientIp} for audit logging (SEC-15). */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
class ClientIpFilter extends OncePerRequestFilter {

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    try (ClientIp.Scope ignored = ClientIp.bind(request.getRemoteAddr())) {
      chain.doFilter(request, response);
    }
  }
}
