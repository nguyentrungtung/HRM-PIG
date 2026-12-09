/**
 * Shared kernel: base entity, error model (RFC 9457), paging, cache and Redis access. Open module —
 * every other module may use it (.agent/rules/project/modules.md).
 */
@ApplicationModule(type = ApplicationModule.Type.OPEN)
package vn.hrmpig.shared;

import org.springframework.modulith.ApplicationModule;
