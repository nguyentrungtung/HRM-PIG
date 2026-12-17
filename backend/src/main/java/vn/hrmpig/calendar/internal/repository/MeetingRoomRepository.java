package vn.hrmpig.calendar.internal.repository;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.hrmpig.calendar.internal.entity.MeetingRoom;

/** Meeting rooms; Hibernate filters and RLS restrict them to visible companies. */
public interface MeetingRoomRepository extends JpaRepository<MeetingRoom, UUID> {

  /** Rooms of a company by name. */
  List<MeetingRoom> findByCompanyIdOrderByNameAsc(UUID companyId);

  /** Active rooms of a company by name. */
  List<MeetingRoom> findByCompanyIdAndActiveTrueOrderByNameAsc(UUID companyId);

  /** Whether another room of the company already uses {@code name} (case-insensitive). */
  boolean existsByCompanyIdAndNameIgnoreCaseAndIdNot(UUID companyId, String name, UUID exceptId);

  /** Whether a room of the company already uses {@code name} (case-insensitive). */
  boolean existsByCompanyIdAndNameIgnoreCase(UUID companyId, String name);
}
