package vn.hrmpig.onboarding.internal.dto;

import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import vn.hrmpig.asset.AssetFacade;

/** Complete a checklist item (for ASSET_RETURN items, {@code returnCondition} is required). */
public record CompleteChecklistItemRequest(
    AssetFacade.ReturnCondition returnCondition, LocalDate date, @Size(max = 500) String note) {}
