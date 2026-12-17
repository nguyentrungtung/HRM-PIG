package vn.hrmpig.shared.redis;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.context.SmartLifecycle;
import org.springframework.data.redis.connection.stream.Consumer;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.connection.stream.ReadOffset;
import org.springframework.data.redis.connection.stream.RecordId;
import org.springframework.data.redis.connection.stream.StreamOffset;
import org.springframework.data.redis.connection.stream.StreamReadOptions;
import org.springframework.data.redis.connection.stream.StreamRecords;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;

/**
 * Spring Data Redis implementation of {@link RedisStreamQueue} supporting consumer groups,
 * exponential backoff retries up to {@code maxRetries}, dead-letter routing to {@code jobs:dead},
 * and graceful shutdown (ADR-0005, ADR-0011).
 */
class SpringRedisStreamQueue implements RedisStreamQueue, SmartLifecycle, DisposableBean {

  private static final Logger LOG = LoggerFactory.getLogger(SpringRedisStreamQueue.class);
  private static final int BATCH_COUNT = 10;

  private final StringRedisTemplate redis;
  private final RedisStreamProperties properties;
  private final ExecutorService workers = Executors.newVirtualThreadPerTaskExecutor();
  private final ScheduledExecutorService retries =
      Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "hrm-redis-stream-retry");
        t.setDaemon(true);
        return t;
      });
  private final Set<SubscriptionHandle> subscriptions = ConcurrentHashMap.newKeySet();
  private final AtomicBoolean active = new AtomicBoolean(true);
  private final AtomicBoolean closed = new AtomicBoolean(false);

  SpringRedisStreamQueue(StringRedisTemplate redis, RedisStreamProperties properties) {
    this.redis = redis;
    this.properties = properties;
  }

  @Override
  public String enqueue(String streamName, String jobId, Map<String, String> fields) {
    return append(RedisStreamCodec.streamKey(streamName), jobId, 1, fields);
  }

  @Override
  public AutoCloseable subscribe(
      String streamName, String consumerGroup, StreamJobHandler handler) {
    String key = RedisStreamCodec.streamKey(streamName);
    ensureGroup(key, consumerGroup);
    String consumer = "worker-" + UUID.randomUUID().toString().substring(0, 8);
    SubscriptionHandle handle = new SubscriptionHandle(key, consumerGroup, consumer, handler);
    subscriptions.add(handle);
    launchIfActive(handle);
    return handle;
  }

  @Override
  public void start() {
    if (closed.get() || !active.compareAndSet(false, true)) {
      return;
    }
    subscriptions.forEach(this::launchIfActive);
  }

  @Override
  public void stop() {
    active.set(false);
    subscriptions.forEach(SubscriptionHandle::pause);
  }

  @Override
  public boolean isRunning() {
    return isLive();
  }

  private boolean isLive() {
    return active.get() && !closed.get();
  }

  @Override
  public int getPhase() {
    return Integer.MAX_VALUE;
  }

  @Override
  public long streamLength(String streamName) {
    Long size = redis.opsForStream().size(RedisStreamCodec.streamKey(streamName));
    return size == null ? 0L : size;
  }

  @Override
  public void destroy() {
    closed.set(true);
    stop();
    subscriptions.forEach(SubscriptionHandle::stop);
    subscriptions.clear();
    retries.shutdownNow();
    workers.shutdownNow();
  }

  private void launchIfActive(SubscriptionHandle handle) {
    if (!properties.enabled() || !isLive()) {
      return;
    }
    synchronized (handle) {
      if (isLive() && handle.running.get()) {
        handle.cancelTask();
        long epoch = handle.epoch.incrementAndGet();
        handle.task = workers.submit(() -> pollLoop(handle, epoch));
      }
    }
  }

  private String append(String key, String jobId, int attempt, Map<String, String> fields) {
    Map<String, String> body = RedisStreamCodec.buildBody(jobId, attempt, fields);
    RecordId id = redis.opsForStream().add(StreamRecords.string(body).withStreamKey(key));
    return id == null ? "" : id.getValue();
  }

  private void ensureGroup(String key, String group) {
    try {
      redis.execute(
          (RedisCallback<Void>)
              conn -> {
                conn.streamCommands()
                    .xGroupCreate(
                        key.getBytes(StandardCharsets.UTF_8), group, ReadOffset.from("0-0"), true);
                return null;
              });
    } catch (RuntimeException ex) {
      if (!RedisStreamCodec.isBusyGroup(ex)) {
        throw ex;
      }
    }
  }

  private void pollLoop(SubscriptionHandle handle, long epoch) {
    ReadOffset offset = ReadOffset.from("0");
    while (canPoll(handle, epoch)) {
      offset = pollOnce(handle, epoch, offset);
    }
  }

  private boolean canPoll(SubscriptionHandle handle, long epoch) {
    return isLive() && handle.isActive(epoch) && !Thread.currentThread().isInterrupted();
  }

  @SuppressWarnings("unchecked")
  private ReadOffset pollOnce(SubscriptionHandle handle, long epoch, ReadOffset offset) {
    try {
      StreamReadOptions opts =
          StreamReadOptions.empty()
              .count(BATCH_COUNT)
              .block(Duration.ofMillis(properties.pollTimeoutMs()));
      List<MapRecord<String, Object, Object>> records =
          redis
              .opsForStream()
              .read(
                  Consumer.from(handle.group, handle.consumer),
                  opts,
                  StreamOffset.create(handle.key, offset));
      if (records != null) {
        records.forEach(rec -> processRecord(handle, rec));
      }
    } catch (IllegalStateException ex) {
      handle.pause();
    } catch (RuntimeException ex) {
      if (canPoll(handle, epoch)) {
        LOG.warn("Redis Stream read failed stream={} group={}", handle.key, handle.group, ex);
        sleepQuietly(Math.min(properties.pollTimeoutMs(), 500L));
      }
    }
    return ReadOffset.lastConsumed();
  }

  private void processRecord(SubscriptionHandle handle, MapRecord<String, Object, Object> record) {
    StreamJob job = RedisStreamCodec.toStreamJob(record);
    try {
      handle.handler.handle(job);
      ack(handle.key, handle.group, record.getId());
    } catch (RuntimeException ex) {
      handleFailure(handle, record.getId(), job, ex);
    }
  }

  private void handleFailure(
      SubscriptionHandle handle, RecordId recordId, StreamJob job, RuntimeException ex) {
    String error = RedisStreamCodec.errorSummary(ex);
    if (job.attempt() < properties.maxRetries()) {
      int nextAttempt = job.attempt() + 1;
      long delayMs = properties.retryBackoffMs() * (1L << Math.min(job.attempt() - 1, 5));
      LOG.warn(
          "Redis Stream job failed, retrying stream={} jobId={} attempt={}/{}",
          handle.key,
          job.jobId(),
          nextAttempt,
          properties.maxRetries(),
          ex);
      ack(handle.key, handle.group, recordId);
      scheduleRetry(handle.key, job, nextAttempt, delayMs);
      return;
    }
    LOG.error("Redis Stream job exhausted retries stream={} jobId={}", handle.key, job.jobId(), ex);
    routeToDeadLetter(handle, job, error);
    ack(handle.key, handle.group, recordId);
  }

  private void scheduleRetry(String key, StreamJob job, int nextAttempt, long delayMs) {
    if (closed.get()) {
      return;
    }
    retries.schedule(() -> enqueueRetry(key, job, nextAttempt), delayMs, TimeUnit.MILLISECONDS);
  }

  private void enqueueRetry(String key, StreamJob job, int nextAttempt) {
    if (closed.get()) {
      return;
    }
    try {
      append(key, job.jobId(), nextAttempt, job.fields());
    } catch (RuntimeException ex) {
      LOG.error("Failed to re-enqueue retry stream={} jobId={}", key, job.jobId(), ex);
    }
  }

  private void routeToDeadLetter(SubscriptionHandle handle, StreamJob job, String error) {
    String deadKey = RedisStreamCodec.streamKey(properties.deadLetterStream());
    append(
        deadKey,
        job.jobId(),
        job.attempt(),
        RedisStreamCodec.deadLetterFields(handle.key, job, error));
    try {
      handle.handler.onDeadLetter(job, error);
    } catch (RuntimeException callbackEx) {
      LOG.warn(
          "Dead-letter callback failed stream={} jobId={}", handle.key, job.jobId(), callbackEx);
    }
  }

  private void ack(String key, String group, RecordId id) {
    redis.opsForStream().acknowledge(key, group, id);
  }

  private static void sleepQuietly(long ms) {
    try {
      Thread.sleep(ms);
    } catch (InterruptedException ignored) {
      Thread.currentThread().interrupt();
    }
  }

  private final class SubscriptionHandle implements AutoCloseable {
    final String key;
    final String group;
    final String consumer;
    final StreamJobHandler handler;
    final AtomicBoolean running = new AtomicBoolean(true);
    final AtomicLong epoch = new AtomicLong(0);
    Future<?> task;

    SubscriptionHandle(String key, String group, String consumer, StreamJobHandler handler) {
      this.key = key;
      this.group = group;
      this.consumer = consumer;
      this.handler = handler;
    }

    boolean isActive(long myEpoch) {
      return running.get() && epoch.get() == myEpoch;
    }

    synchronized void cancelTask() {
      if (task != null) {
        task.cancel(true);
        task = null;
      }
    }

    synchronized void pause() {
      epoch.incrementAndGet();
      cancelTask();
    }

    synchronized void stop() {
      running.set(false);
      pause();
    }

    @Override
    public void close() {
      stop();
      subscriptions.remove(this);
    }
  }
}
