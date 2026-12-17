/**
 * Correspondence: incoming/outgoing letter registers, sequential numbering, routing/assignment with
 * due-date reminders, and workflow approval integration (US-42, US-43, UC-25, UC-26, BR-34, BR-35).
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
package vn.hrmpig.correspondence;

import org.springframework.modulith.ApplicationModule;
