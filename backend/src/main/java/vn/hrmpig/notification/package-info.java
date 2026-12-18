/**
 * Notification: in-app notifications, outbox e-mail delivery and internal company/unit
 * announcements (US-15, US-16, US-17, BR-19). Bottom of the module DAG: no other module depends on
 * it.
 */
@ApplicationModule(
    allowedDependencies = {
      "shared",
      "organization",
      "identity",
      "employee",
      "workflow",
      "document",
      "calendar",
      "correspondence",
      "payroll"
    })
package vn.hrmpig.notification;

import org.springframework.modulith.ApplicationModule;
