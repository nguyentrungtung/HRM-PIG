package vn.hrmpig.identity.internal.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.hrmpig.identity.internal.entity.KnownDevice;

/** Browsers an account signed in from. */
public interface KnownDeviceRepository extends JpaRepository<KnownDevice, UUID> {

  /** The browser whose cookie token hashes to {@code tokenHash}. */
  Optional<KnownDevice> findByAccountIdAndTokenHash(UUID accountId, String tokenHash);

  /** True once the account has signed in from any browser. */
  boolean existsByAccountId(UUID accountId);

  /** Every browser of the account. */
  List<KnownDevice> findByAccountId(UUID accountId);
}
