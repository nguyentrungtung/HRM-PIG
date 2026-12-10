package vn.hrmpig.identity.internal.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.hrmpig.identity.internal.entity.OneTimeToken;

/** One-time tokens, looked up by their hash only. */
public interface OneTimeTokenRepository extends JpaRepository<OneTimeToken, UUID> {

  /** The token whose SHA-256 is {@code tokenHash}. */
  Optional<OneTimeToken> findByTokenHash(String tokenHash);

  /** Tokens of an account not used yet (revoked when a new invitation is sent). */
  List<OneTimeToken> findByAccountIdAndPurposeAndUsedAtIsNull(UUID accountId, String purpose);
}
