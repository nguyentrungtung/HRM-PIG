package vn.hrmpig.document;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Read-only summary of expiring documents for the HR dashboard (US-48, BR-23). */
public record ExpiringDocumentsSummary(boolean accessible, long totalCount, List<Item> items) {

  /** Query parameters for {@link DocumentFacade#expiringSummary(Query)}. */
  public record Query(
      Set<UUID> companyIds, Set<UUID> unitFilter, LocalDate from, LocalDate to, int limit) {}

  /** Single expiring document entry, already masked when {@code canAccess} is false. */
  public record Item(ExpiringDocumentItem document, boolean canAccess) {}
}
