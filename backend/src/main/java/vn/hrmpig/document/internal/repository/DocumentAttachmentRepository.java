package vn.hrmpig.document.internal.repository;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.hrmpig.document.internal.entity.DocumentAttachment;

/** Repository for files other modules own. */
public interface DocumentAttachmentRepository extends JpaRepository<DocumentAttachment, UUID> {}
