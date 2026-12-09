package vn.hrmpig.identity.internal.repository;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.hrmpig.identity.internal.entity.Account;

/** Accounts by id and by e-mail (case-insensitive, matches the {@code lower(email)} index). */
public interface AccountRepository extends JpaRepository<Account, UUID> {

  /** Finds an account by e-mail, ignoring case. */
  Optional<Account> findByEmailIgnoreCase(String email);
}
