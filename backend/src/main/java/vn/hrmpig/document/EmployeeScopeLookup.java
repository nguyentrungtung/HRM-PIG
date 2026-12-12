package vn.hrmpig.document;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * SPI implemented by the {@code employee} module so {@code document} can verify employee scope
 * without creating a module cycle (ADR-0010).
 */
public interface EmployeeScopeLookup {

  /** Routing and display summary of an employee visible under current RLS. */
  record EmployeeScope(
      UUID id,
      UUID groupId,
      UUID companyId,
      UUID unitId,
      UUID accountId,
      String code,
      String fullName) {}

  /** Returns the employee routing and display summary if visible under current RLS. */
  Optional<EmployeeScope> find(UUID employeeId);

  /** Returns active employees of a company keyed by id in a single query. */
  Map<UUID, EmployeeScope> findActiveByCompany(UUID companyId);

  /** Returns the unit id of the employee linked to {@code accountId} in {@code companyId}. */
  Optional<UUID> findUnitIdByAccount(UUID companyId, UUID accountId);
}
