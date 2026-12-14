/**
 * Advance: purchasing advance requests routed through workflow, HR disbursement, settlement with
 * receipts, overdue tracking, and asset creation from settlement lines (US-54, US-55, BR-45;
 * ADR-0022).
 */
@ApplicationModule(
    allowedDependencies = {
      "shared",
      "audit",
      "organization",
      "identity",
      "employee",
      "workflow",
      "document",
      "asset"
    })
package vn.hrmpig.advance;

import org.springframework.modulith.ApplicationModule;
