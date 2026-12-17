package vn.hrmpig.shared.redis;

/** Every Redis key prefix in one place (ADR-0011). */
public final class RedisKeys {

  /** Spring Cache entries: {@code hrm:cache:<cache-name>::<key>}. */
  public static final String CACHE_PREFIX = "hrm:cache:";

  /** Spring Session data (ADR-0004). */
  public static final String SESSION_NAMESPACE = "hrm:session";

  /** Redis Streams of background jobs (ADR-0005). */
  public static final String JOBS_PREFIX = "jobs:";

  /** Distributed locks (ShedLock, ADR-0005). */
  public static final String LOCK_PREFIX = "lock:";

  /** Pub/Sub channels for real-time cross-instance fan-out (ADR-0024). */
  public static final String PUBSUB_PREFIX = "hrm:pubsub:";

  private RedisKeys() {}
}
