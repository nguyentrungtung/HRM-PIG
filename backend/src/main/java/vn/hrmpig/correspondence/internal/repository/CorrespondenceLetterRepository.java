package vn.hrmpig.correspondence.internal.repository;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.hrmpig.correspondence.internal.entity.CorrespondenceLetter;

/** Incoming and outgoing correspondence letters scoped by tenant filter and RLS. */
public interface CorrespondenceLetterRepository
    extends JpaRepository<CorrespondenceLetter, UUID>,
        JpaSpecificationExecutor<CorrespondenceLetter> {

  /** Locks a letter row with {@code SELECT ... FOR UPDATE}. */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select l from CorrespondenceLetter l where l.id = :id")
  Optional<CorrespondenceLetter> findForUpdateById(@Param("id") UUID id);

  /** Locks the outgoing letter linked to {@code requestId} for atomic approval numbering. */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select l from CorrespondenceLetter l where l.workflowRequestId = :requestId")
  Optional<CorrespondenceLetter> findForUpdateByWorkflowRequestId(
      @Param("requestId") UUID requestId);
}
