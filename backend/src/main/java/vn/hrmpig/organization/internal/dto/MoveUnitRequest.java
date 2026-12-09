package vn.hrmpig.organization.internal.dto;

import java.util.UUID;

/**
 * Move a unit with its subtree (AC7).
 *
 * @param parentId new parent of the same company, {@code null} = top level
 */
public record MoveUnitRequest(UUID parentId) {}
