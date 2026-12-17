package vn.hrmpig.correspondence.internal.dto;

/** Purpose of a correspondence attachment upload (validates accepted MIME types). */
public enum AttachmentKind {
  /** Signed/official letter scan: PDF, JPG, PNG. */
  SCAN,
  /** Draft attachment: PDF, JPG, PNG, DOC, DOCX. */
  DRAFT
}
