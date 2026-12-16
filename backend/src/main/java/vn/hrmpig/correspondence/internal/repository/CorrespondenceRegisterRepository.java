package vn.hrmpig.correspondence.internal.repository;

import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.hrmpig.correspondence.LetterDirection;
import vn.hrmpig.correspondence.internal.entity.CorrespondenceRegister;

/** Registers scoped by Hibernate tenant filter and PostgreSQL RLS. */
public interface CorrespondenceRegisterRepository
    extends JpaRepository<CorrespondenceRegister, UUID> {

  /** Lists all registers in a company ordered by year descending, direction, and name. */
  List<CorrespondenceRegister> findByCompanyIdOrderByYearDescDirectionAscNameAsc(UUID companyId);

  /** Lists registers in a company filtered by direction and year ordered by name. */
  List<CorrespondenceRegister> findByCompanyIdAndDirectionAndYearOrderByNameAsc(
      UUID companyId, LetterDirection direction, int year);

  /** Batch-loads registers by ids. */
  List<CorrespondenceRegister> findByIdIn(Collection<UUID> ids);

  /** Locks a register row with {@code SELECT ... FOR UPDATE} for sequential numbering. */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select r from CorrespondenceRegister r where r.id = :id")
  Optional<CorrespondenceRegister> findForUpdateById(@Param("id") UUID id);

  /** Checks case-insensitive register name uniqueness within a company, direction, and year. */
  boolean existsByCompanyIdAndDirectionAndYearAndNameIgnoreCaseAndIdNot(
      UUID companyId, LetterDirection direction, int year, String name, UUID id);

  /** Finds the active default register for a company, direction, and year. */
  Optional<CorrespondenceRegister> findByCompanyIdAndDirectionAndYearAndIsDefaultTrueAndActiveTrue(
      UUID companyId, LetterDirection direction, int year);
}
