/**
 * Reporting: access audit log search/export (US-51), consolidated HR headcount reports (US-23), and
 * HR dashboard overview (US-48). Public API: {@link vn.hrmpig.reporting.ReportingFacade}
 * (.agent/rules/project/modules.md).
 */
@ApplicationModule(
    allowedDependencies = {
      "shared",
      "audit",
      "organization",
      "identity",
      "employee",
      "workflow",
      "document"
    })
package vn.hrmpig.reporting;

import org.springframework.modulith.ApplicationModule;
