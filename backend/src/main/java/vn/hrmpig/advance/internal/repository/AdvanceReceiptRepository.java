package vn.hrmpig.advance.internal.repository;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.hrmpig.advance.internal.entity.AdvanceReceipt;

/** Receipt files attached to an advance. */
public interface AdvanceReceiptRepository extends JpaRepository<AdvanceReceipt, UUID> {

  /** Finds a receipt belonging to {@code advanceId}. */
  Optional<AdvanceReceipt> findByAdvanceIdAndAttachmentId(UUID advanceId, UUID attachmentId);
}
