/**
 * Document: Garage S3 file storage, ClamAV scanning, employee documents, document types, and daily
 * expiry reminders (US-24, US-25, BR-22, BR-23; TASK-038).
 */
@ApplicationModule(allowedDependencies = {"shared", "audit", "identity", "organization"})
package vn.hrmpig.document;

import org.springframework.modulith.ApplicationModule;
