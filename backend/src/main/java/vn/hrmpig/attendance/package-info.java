/**
 * Attendance: shifts, weekly days off, holidays, shift assignments, and schedule calculators
 * (US-19, BR-14, BR-15; TASK-032). Punches and monthly timesheets follow in TASK-034 and TASK-036.
 */
@ApplicationModule(
    allowedDependencies = {
      "shared",
      "audit",
      "organization",
      "identity",
      "employee",
      "workflow",
      "leave"
    })
package vn.hrmpig.attendance;

import org.springframework.modulith.ApplicationModule;
