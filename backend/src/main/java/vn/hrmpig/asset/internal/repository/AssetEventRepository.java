package vn.hrmpig.asset.internal.repository;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.hrmpig.asset.internal.entity.AssetEvent;

/** Repository for the append-only asset history. */
public interface AssetEventRepository extends JpaRepository<AssetEvent, UUID> {

  /** History of an asset, newest first. */
  List<AssetEvent> findByAssetIdOrderByCreatedAtDescIdDesc(UUID assetId);
}
