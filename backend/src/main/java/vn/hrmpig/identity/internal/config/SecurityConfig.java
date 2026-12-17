package vn.hrmpig.identity.internal.config;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextHolderFilter;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import tools.jackson.databind.json.JsonMapper;
import vn.hrmpig.shared.CommonErrorCode;
import vn.hrmpig.shared.ErrorCode;
import vn.hrmpig.shared.ProblemDetails;

/**
 * Deny by default; session in Redis (Spring Session), CSRF cookie-to-header for the SPA (ADR-0004,
 * ADR-0013). Security failures are RFC 9457 problems like every other error.
 */
@Configuration(proxyBeanMethods = false)
@EnableMethodSecurity
class SecurityConfig {

  @Bean
  SecurityContextRepository securityContextRepository() {
    return new HttpSessionSecurityContextRepository();
  }

  @Bean
  SecurityFilterChain apiSecurity(
      HttpSecurity http,
      SecurityContextRepository contextRepository,
      JsonMapper json,
      RequestAccess access) {
    http.addFilterAfter(new AccountAccessFilter(access), SecurityContextHolderFilter.class)
        .csrf(csrf -> csrf.csrfTokenRepository(CookieCsrfTokenRepository.withHttpOnlyFalse()).spa())
        .securityContext(context -> context.securityContextRepository(contextRepository))
        .authorizeHttpRequests(auth ->
            auth.dispatcherTypeMatchers(DispatcherType.ASYNC)
                .permitAll()
                .requestMatchers(
                    HttpMethod.GET, "/api/v1/health", "/api/v1/auth/csrf", "/actuator/health/**")
                .permitAll()
                .requestMatchers(HttpMethod.POST, "/api/v1/auth/login", "/api/v1/auth/activate")
                .permitAll()
                .requestMatchers("/error")
                .permitAll()
                .anyRequest()
                .authenticated())
        .exceptionHandling(errors ->
            errors
                .authenticationEntryPoint((request, response, ex) ->
                    write(
                        json,
                        request,
                        response,
                        CommonErrorCode.UNAUTHENTICATED,
                        "Authentication required"))
                .accessDeniedHandler((request, response, ex) ->
                    write(json, request, response, CommonErrorCode.FORBIDDEN, "Access denied")))
        .formLogin(AbstractHttpConfigurer::disable)
        .httpBasic(AbstractHttpConfigurer::disable)
        .logout(AbstractHttpConfigurer::disable)
        .requestCache(AbstractHttpConfigurer::disable);
    return http.build();
  }

  private static void write(
      JsonMapper json,
      HttpServletRequest request,
      HttpServletResponse response,
      ErrorCode errorCode,
      String detail)
      throws IOException {
    if (response.isCommitted()) {
      return;
    }
    ProblemDetail problem = ProblemDetails.of(errorCode, detail, request);
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("type", problem.getType() == null ? "about:blank" : problem.getType().toString());
    body.put(
        "title",
        problem.getTitle() == null ? errorCode.status().getReasonPhrase() : problem.getTitle());
    body.put("status", problem.getStatus());
    body.put("detail", problem.getDetail());
    body.put("instance", request.getRequestURI());
    if (problem.getProperties() != null) {
      body.putAll(problem.getProperties());
    }
    response.setStatus(errorCode.status().value());
    response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
    json.writeValue(response.getOutputStream(), body);
  }
}
