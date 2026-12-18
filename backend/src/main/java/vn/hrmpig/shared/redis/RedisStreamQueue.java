package vn.hrmpig.shared.redis;

import java.util.Map;

/**
 * Redis Streams job queue abstraction inside {@code shared.redis} so {@code
 * ArchitectureTest.redisOnlyInShared} remains enforced (ADR-0005, ADR-0011).
 */
public interface RedisStreamQueue {

  /** One job record delivered from a Redis Stream. */
  record StreamJob(String recordId, String jobId, int attempt, Map<String, String> fields) {
    /** Copies payload fields defensively. */
    public StreamJob {
      fields = fields == null ? Map.of() : Map.copyOf(fields);
    }
  }

  /** Consumer callback invoked for each job delivered on a stream. */
  @FunctionalInterface
  interface StreamJobHandler {

    /** Processes one job; throw a {@link RuntimeException} to trigger retry / dead-letter. */
    void handle(StreamJob job);

    /** Invoked once when the job exceeds {@code maxRetries} and is routed to {@code jobs:dead}. */
    default void onDeadLetter(StreamJob job, String error) {
      // default no-op
    }
  }

  /** Appends a job to {@code jobs:<streamName>} with attempt 1 and returns the Redis record id. */
  String enqueue(String streamName, String jobId, Map<String, String> fields);

  /**
   * Starts consuming {@code jobs:<streamName>} under {@code consumerGroup}; closing the returned
   * handle stops the polling loop cleanly.
   */
  AutoCloseable subscribe(String streamName, String consumerGroup, StreamJobHandler handler);

  /** Returns the current number of entries in {@code jobs:<streamName>}. */
  long streamLength(String streamName);
}
