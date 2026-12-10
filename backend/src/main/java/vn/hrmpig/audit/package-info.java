/**
 * Audit: append-only log of views of sensitive personal data and of changes to records (BR-20).
 * Public API: {@link vn.hrmpig.audit.AuditFacade} (.agent/rules/project/modules.md).
 */
@ApplicationModule(allowedDependencies = "shared")
package vn.hrmpig.audit;

import org.springframework.modulith.ApplicationModule;
