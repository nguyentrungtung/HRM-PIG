package vn.hrmpig.shared.internal.web;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import java.io.IOException;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import vn.hrmpig.shared.web.ClientIp;

/** Captures the caller IP during HTTP requests and clears the ThreadLocal afterwards (SEC-15). */
class ClientIpFilterTest {

  @Test
  void bindsRemoteAddrAndClearsAfterRequest() throws ServletException, IOException {
    ClientIpFilter filter = new ClientIpFilter();
    MockHttpServletRequest request = new MockHttpServletRequest();
    request.setRemoteAddr("203.0.113.42");
    MockHttpServletResponse response = new MockHttpServletResponse();
    AtomicReference<String> seenInside = new AtomicReference<>();

    filter.doFilter(
        request,
        response,
        new MockFilterChain() {
          @Override
          public void doFilter(ServletRequest req, ServletResponse res) {
            seenInside.set(ClientIp.current());
          }
        });

    assertThat(seenInside.get()).isEqualTo("203.0.113.42");
    assertThat(ClientIp.current()).isNull();
  }
}
