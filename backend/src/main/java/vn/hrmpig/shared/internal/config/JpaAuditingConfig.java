package vn.hrmpig.shared.internal.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

/**
 * Fills {@code created_at}/{@code updated_at}. The auditor ({@code created_by}) is wired with
 * Spring Security in TASK-012.
 */
@Configuration(proxyBeanMethods = false)
@EnableJpaAuditing
class JpaAuditingConfig {}
