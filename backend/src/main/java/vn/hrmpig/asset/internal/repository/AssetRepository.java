package vn.hrmpig.asset.internal.repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.hrmpig.asset.internal.entity.Asset;

/** Repository for assets. */
public interface AssetRepository
    extends JpaRepository<Asset, UUID>, JpaSpecificationExecutor<Asset> {

  /** Whether the company has an asset with this code, case ignored. */
  @Query(
      "select count(a) > 0 from Asset a where a.companyId = :companyId"
          + " and upper(a.code) = upper(:code)")
  boolean codeTaken(@Param("companyId") UUID companyId, @Param("code") String code);

  /** Whether an asset other than {@code id} has this code, case ignored. */
  @Query(
      "select count(a) > 0 from Asset a where a.companyId = :companyId"
          + " and upper(a.code) = upper(:code) and a.id <> :id")
  boolean codeTakenByOther(
      @Param("companyId") UUID companyId, @Param("code") String code, @Param("id") UUID id);

  /** Assets an employee holds, by code. */
  List<Asset> findByHolderEmployeeIdOrderByCodeAsc(UUID holderEmployeeId);

  /** Assets of {@code companyId} matching any upper-cased code in {@code upperCodes}. */
  @Query("select a from Asset a where a.companyId = :companyId and upper(a.code) in :upperCodes")
  List<Asset> findByCompanyIdAndUpperCodeIn(
      @Param("companyId") UUID companyId, @Param("upperCodes") Collection<String> upperCodes);
}
