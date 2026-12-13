/**
 * Asset: asset types with a code prefix, assets with generated codes and QR labels, a holder or a
 * location, and their append-only history (US-37, US-39, BR-31; TASK-060). Photos are stored through
 * {@link vn.hrmpig.document.AttachmentFacade} (ADR-0022).
 */
@ApplicationModule(
    allowedDependencies = {"shared", "audit", "organization", "identity", "employee", "document"})
package vn.hrmpig.asset;

import org.springframework.modulith.ApplicationModule;
