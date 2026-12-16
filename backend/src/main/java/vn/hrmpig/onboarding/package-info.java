/**
 * Onboarding &amp; offboarding: company checklist templates, generated checklists for new hires and
 * leavers, simple asset reclamation through {@link vn.hrmpig.asset.AssetFacade}, and blocking
 * offboarding closure until all items are completed or skipped with a reason (US-46, US-47, UC-28,
 * BR-37).
 */
@ApplicationModule(
    allowedDependencies = {"shared", "organization", "identity", "employee", "asset"})
package vn.hrmpig.onboarding;

import org.springframework.modulith.ApplicationModule;
