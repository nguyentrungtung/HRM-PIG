/**
 * Employee: employee records with encrypted sensitive fields (US-02, ADR-0013), "my profile"
 * (US-05), and the link between a record and its login account. Every view of sensitive fields and
 * every change is written to the audit log (BR-20) (.agent/rules/project/modules.md).
 */
@ApplicationModule(
    allowedDependencies = {"shared", "audit", "organization", "identity", "document"})
package vn.hrmpig.employee;

import org.springframework.modulith.ApplicationModule;
