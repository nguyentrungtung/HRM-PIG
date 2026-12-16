/**
 * Calendar: company/personal events, recurrence expansion, auto-events (approved leaves, holidays,
 * birthdays, expiring contracts/documents), and event reminders (US-44, US-45, BR-36; TASK-069).
 */
@ApplicationModule(
    allowedDependencies = {
      "shared",
      "organization",
      "identity",
      "employee",
      "document",
      "workflow",
      "attendance"
    })
package vn.hrmpig.calendar;

import org.springframework.modulith.ApplicationModule;
