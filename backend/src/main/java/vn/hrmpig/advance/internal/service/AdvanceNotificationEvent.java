package vn.hrmpig.advance.internal.service;

import java.util.UUID;

/** Internal outbox event triggering post-commit notification e-mails (CONFIRMED 2026-12-13). */
record AdvanceNotificationEvent(UUID advanceId, UUID companyId, Kind kind) {

  enum Kind {
    NEED_DISBURSEMENT,
    DISBURSED,
    RETURNED,
    SETTLED
  }
}
