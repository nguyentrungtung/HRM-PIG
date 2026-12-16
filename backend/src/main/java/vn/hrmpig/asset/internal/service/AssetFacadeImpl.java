package vn.hrmpig.asset.internal.service;

import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.asset.AssetFacade;
import vn.hrmpig.asset.internal.dto.AssetRequest;
import vn.hrmpig.asset.internal.dto.AssetResponse;
import vn.hrmpig.asset.internal.repository.AssetRepository;

/** Public API of the asset module for other modules (ADR-0022, TASK-072). */
@Service
class AssetFacadeImpl implements AssetFacade {

  private final AssetRepository assets;
  private final AssetService assetService;
  private final ChecklistAssetReturner checklistReturner;

  AssetFacadeImpl(
      AssetRepository assets, AssetService assetService, ChecklistAssetReturner checklistReturner) {
    this.assets = assets;
    this.assetService = assetService;
    this.checklistReturner = checklistReturner;
  }

  @Override
  @Transactional(readOnly = true)
  public List<HeldAsset> heldBy(UUID employeeId) {
    return assets.findByHolderEmployeeIdOrderByCodeAsc(employeeId).stream()
        .map(a -> new HeldAsset(a.getId(), a.getCode(), a.getName(), a.getSince()))
        .toList();
  }

  @Override
  @Transactional
  public CreatedAsset createFromSource(UUID companyId, NewAsset asset) {
    AssetResponse created =
        assetService.create(
            companyId,
            new AssetRequest(
                asset.typeId(),
                asset.code(),
                asset.name(),
                asset.serial(),
                asset.value(),
                asset.purchaseDate(),
                asset.supplier(),
                asset.note(),
                asset.sourceRef(),
                null));
    return new CreatedAsset(created.id(), created.code());
  }

  @Override
  @Transactional
  public ReturnOutcome returnFromChecklist(ChecklistReturn command) {
    return checklistReturner.returnFromChecklist(command);
  }
}
