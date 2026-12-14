package vn.hrmpig.advance.internal.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.hrmpig.advance.internal.entity.AdvanceSettlementLine;

/** Settlement lines belonging to an advance. */
public interface AdvanceSettlementLineRepository
    extends JpaRepository<AdvanceSettlementLine, UUID> {

  /** Lines of an advance in display order. */
  List<AdvanceSettlementLine> findByAdvanceIdOrderByPositionAsc(UUID advanceId);

  /** Finds a specific line belonging to an advance. */
  Optional<AdvanceSettlementLine> findByIdAndAdvanceId(UUID id, UUID advanceId);

  /** Deletes all lines of an advance before replacement. */
  void deleteByAdvanceId(UUID advanceId);
}
