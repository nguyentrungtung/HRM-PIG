package vn.hrmpig.identity.internal.dto;

import jakarta.validation.constraints.NotNull;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.Feature;

/**
 * One granted action on one function group.
 *
 * @param feature function group
 * @param action action
 */
public record PermissionDto(@NotNull Feature feature, @NotNull Action action) {}
