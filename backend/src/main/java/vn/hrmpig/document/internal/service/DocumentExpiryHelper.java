package vn.hrmpig.document.internal.service;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/** Computes document expiry status and remaining days (US-25, BR-22). */
final class DocumentExpiryHelper {

  private DocumentExpiryHelper() {}

  static String status(LocalDate expiresAt, LocalDate today, int noticeDays) {
    if (expiresAt == null) {
      return "NORMAL";
    }
    if (expiresAt.isBefore(today)) {
      return "EXPIRED";
    }
    return !expiresAt.isAfter(today.plusDays(noticeDays)) ? "EXPIRING_SOON" : "NORMAL";
  }

  static Long daysRemaining(LocalDate expiresAt, LocalDate today) {
    return expiresAt == null ? null : ChronoUnit.DAYS.between(today, expiresAt);
  }
}
