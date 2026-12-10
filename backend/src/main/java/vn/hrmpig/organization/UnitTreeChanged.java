package vn.hrmpig.organization;

import java.util.UUID;

/**
 * A company's unit tree changed shape (unit added, moved or deleted): anything derived from the
 * tree, such as data scopes reaching a unit and its sub-units, must be recomputed.
 *
 * @param companyId the company whose tree changed
 */
public record UnitTreeChanged(UUID companyId) {}
