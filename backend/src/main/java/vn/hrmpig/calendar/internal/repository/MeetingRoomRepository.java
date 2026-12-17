package vn.hrmpig.calendar.internal.repository;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.hrmpig.calendar.internal.entity.MeetingRoom;

/** Meeting rooms; Hibernate filters and RLS restrict them to visible companies. */
public interface MeetingRoomRepository extends JpaRepository<MeetingRoom, UUID> {

  /**
   * Locks the room row ({@code SELECT ... FOR UPDATE}) so concurrent booking writes for the same
   * room serialize before overlap checks and GiST exclusion enforcement.
   */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select r from MeetingRoom r where r.id = :id")
  Optional<MeetingRoom> lockById(@Param("id") UUID id);

  /** Rooms of a company by name. */
  List<MeetingRoom> findByCompanyIdOrderByNameAsc(UUID companyId);

  /** Active rooms of a company by name. */
  List<MeetingRoom> findByCompanyIdAndActiveTrueOrderByNameAsc(UUID companyId);

  /** Whether another room of the company already uses {@code name} (case-insensitive). */
  boolean existsByCompanyIdAndNameIgnoreCaseAndIdNot(UUID companyId, String name, UUID exceptId);

  /** Whether a room of the company already uses {@code name} (case-insensitive). */
  boolean existsByCompanyIdAndNameIgnoreCase(UUID companyId, String name);
}
