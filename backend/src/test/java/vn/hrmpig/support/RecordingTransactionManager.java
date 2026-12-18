package vn.hrmpig.support;

import java.util.ArrayList;
import java.util.List;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;

/**
 * Lightweight {@link org.springframework.transaction.PlatformTransactionManager} for unit tests
 * that tracks whether a transaction is currently open, read-only, committed, or rolled back.
 */
public final class RecordingTransactionManager extends AbstractPlatformTransactionManager {

  private final List<String> events = new ArrayList<>();
  private int activeDepth;

  @Override
  protected Object doGetTransaction() {
    return new Object();
  }

  @Override
  protected void doBegin(Object transaction, TransactionDefinition definition) {
    activeDepth++;
    events.add(definition.isReadOnly() ? "begin-ro" : "begin-rw");
  }

  @Override
  protected void doCommit(DefaultTransactionStatus status) {
    activeDepth--;
    events.add("commit");
  }

  @Override
  protected void doRollback(DefaultTransactionStatus status) {
    activeDepth--;
    events.add("rollback");
  }

  /** Returns whether a transaction is currently active on this test manager. */
  public boolean isActive() {
    return activeDepth > 0;
  }

  /** Returns the recorded sequence of transaction lifecycle events. */
  public List<String> events() {
    return List.copyOf(events);
  }
}
