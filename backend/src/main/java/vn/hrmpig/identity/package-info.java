/**
 * Identity: accounts, login and sessions (ADR-0004, ADR-0013). Roles, permissions and data scope
 * follow in TASK-015 (.agent/rules/project/modules.md).
 */
@ApplicationModule(allowedDependencies = "shared")
package vn.hrmpig.identity;

import org.springframework.modulith.ApplicationModule;
