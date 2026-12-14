package vn.hrmpig.asset.internal.repository;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.hrmpig.asset.internal.entity.AssetType;

/** Repository for asset types. */
public interface AssetTypeRepository extends JpaRepository<AssetType, UUID> {

  /** All types of a company by name. */
  List<AssetType> findByCompanyIdOrderByNameAsc(UUID companyId);

  /** Active types of a company by name. */
  List<AssetType> findByCompanyIdAndActiveTrueOrderByNameAsc(UUID companyId);

  /** Whether another type of the company uses the prefix. */
  boolean existsByCompanyIdAndCodePrefix(UUID companyId, String codePrefix);

  /** Whether a type other than {@code id} uses the prefix. */
  boolean existsByCompanyIdAndCodePrefixAndIdNot(UUID companyId, String codePrefix, UUID id);

  /** Loads a type and locks its row until the transaction ends, so codes are taken one by one. */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select t from AssetType t where t.id = :id")
  Optional<AssetType> lockById(@Param("id") UUID id);
}
