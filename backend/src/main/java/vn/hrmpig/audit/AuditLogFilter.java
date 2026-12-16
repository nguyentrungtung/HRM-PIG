package vn.hrmpig.audit;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

/**
 * Filter criteria when querying {@code audit_log} (US-51).
 *
 * @param companyId optional company filter
 * @param actorId optional actor filter (ignored when {@code systemActorOnly} is {@code true})
 * @param systemActorOnly when {@code true}, matches automated system entries ({@code actor_id IS
 *     NULL})
 * @param entityType optional entity type filter
 * @param entityIds optional set of target entity ids
 * @param action optional action filter
 * @param from optional inclusive lower timestamp bound
 * @param to optional inclusive upper timestamp bound
 */
public record AuditLogFilter(
    UUID companyId,
    UUID actorId,
    boolean systemActorOnly,
    String entityType,
    Set<UUID> entityIds,
    AuditAction action,
    Instant from,
    Instant to) {

  /** Copies target ids defensively. */
  public AuditLogFilter {
    entityIds = entityIds == null ? Set.of() : Set.copyOf(entityIds);
  }
}
