package vn.hrmpig.shared.internal.config;

import java.util.Optional;
import java.util.UUID;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.AuditorAware;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import vn.hrmpig.shared.CurrentUser;

/**
 * Fills {@code created_at/by} and {@code updated_at/by}; the auditor is the logged-in {@link
 * CurrentUser}, or empty for system work (seeding, jobs).
 */
@Configuration(proxyBeanMethods = false)
@EnableJpaAuditing(auditorAwareRef = "currentUserAuditor")
class JpaAuditingConfig {

  @Bean
  AuditorAware<UUID> currentUserAuditor() {
    return () -> {
      Authentication auth = SecurityContextHolder.getContext().getAuthentication();
      return auth != null && auth.getPrincipal() instanceof CurrentUser user
          ? Optional.of(user.id())
          : Optional.empty();
    };
  }
}
