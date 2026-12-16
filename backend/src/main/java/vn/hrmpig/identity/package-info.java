/**
 * Identity: accounts, login, sessions and the tenant context of the caller (ADR-0003, ADR-0004,
 * ADR-0013). Roles, permissions and data scope follow in TASK-015
 * (.agent/rules/project/modules.md).
 */
@ApplicationModule(allowedDependencies = {"shared", "audit", "organization"})
package vn.hrmpig.identity;

import org.springframework.modulith.ApplicationModule;
