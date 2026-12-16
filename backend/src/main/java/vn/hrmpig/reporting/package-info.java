/**
 * Reporting: access audit log search/export (US-51) and consolidated HR headcount reports (US-23).
 * Public API: {@link vn.hrmpig.reporting.ReportingFacade} (.agent/rules/project/modules.md).
 */
@ApplicationModule(
    allowedDependencies = {"shared", "audit", "organization", "identity", "employee"})
package vn.hrmpig.reporting;

import org.springframework.modulith.ApplicationModule;
