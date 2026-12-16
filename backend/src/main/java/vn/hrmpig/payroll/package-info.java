/**
 * Payroll: versioned AST formula sets, dry-run evaluation, overtime rates, and effective-dated
 * insurance/PIT/deduction tables (US-30, US-31, US-32, BR-26, BR-27, BR-28, ADR-0007).
 */
@ApplicationModule(
    allowedDependencies = {
      "shared",
      "audit",
      "organization",
      "identity",
      "employee",
      "workflow",
      "attendance"
    })
package vn.hrmpig.payroll;

import org.springframework.modulith.ApplicationModule;
