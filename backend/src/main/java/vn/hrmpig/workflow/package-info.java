/**
 * Workflow: request types with their fields and conditional, sequential approval routes (US-11,
 * US-12; TASK-026), and the rules that find the approver of each step. Sending and approving
 * requests follow in TASK-028 (.agent/rules/project/modules.md).
 */
@ApplicationModule(
    allowedDependencies = {"shared", "audit", "organization", "identity", "employee"})
package vn.hrmpig.workflow;

import org.springframework.modulith.ApplicationModule;
