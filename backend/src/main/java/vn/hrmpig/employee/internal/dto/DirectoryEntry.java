package vn.hrmpig.employee.internal.dto;

import java.util.List;
import java.util.UUID;

/**
 * Public non-sensitive employee card for the internal directory (US-28, BR-25, TASK-042). Never
 * carries personal or sensitive fields such as {@code leavingOn}, {@code nationalId}, {@code
 * address}, or bank/tax details.
 *
 * @param id employee id
 * @param fullName full name
 * @param jobTitle primary job title
 * @param unitId primary unit id
 * @param unitName primary unit name
 * @param companyId owning company id
 * @param companyName owning company name
 * @param email work email
 * @param phone work phone
 * @param concurrentPosts active concurrent posts held on the business day
 */
public record DirectoryEntry(
    UUID id,
    String fullName,
    String jobTitle,
    UUID unitId,
    String unitName,
    UUID companyId,
    String companyName,
    String email,
    String phone,
    List<ConcurrentPost> concurrentPosts) {

  /**
   * An active concurrent post held in another unit.
   *
   * @param unitId unit id
   * @param unitName unit name
   * @param jobTitle concurrent job title
   */
  public record ConcurrentPost(UUID unitId, String unitName, String jobTitle) {}
}
