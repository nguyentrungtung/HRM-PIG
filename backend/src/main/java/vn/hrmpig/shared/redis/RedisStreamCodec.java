package vn.hrmpig.shared.redis;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.data.redis.connection.stream.MapRecord;
import vn.hrmpig.shared.redis.RedisStreamQueue.StreamJob;

/** Pure codec and key helpers for {@link SpringRedisStreamQueue}. */
final class RedisStreamCodec {

  private static final String META_JOB_ID = "_jobId";
  private static final String META_ATTEMPT = "_attempt";
  private static final int MAX_ERROR_LEN = 400;

  private RedisStreamCodec() {}

  static String streamKey(String name) {
    return name.startsWith(RedisKeys.JOBS_PREFIX) ? name : RedisKeys.JOBS_PREFIX + name;
  }

  static Map<String, String> buildBody(String jobId, int attempt, Map<String, String> fields) {
    Map<String, String> body = new LinkedHashMap<>();
    if (fields != null) {
      body.putAll(fields);
    }
    body.put(META_JOB_ID, jobId);
    body.put(META_ATTEMPT, Integer.toString(attempt));
    return body;
  }

  static Map<String, String> deadLetterFields(String originalKey, StreamJob job, String error) {
    Map<String, String> deadFields = new LinkedHashMap<>(job.fields());
    deadFields.put("_originalStream", originalKey);
    deadFields.put("_attempts", Integer.toString(job.attempt()));
    deadFields.put("_error", truncate(error, MAX_ERROR_LEN));
    deadFields.put("_failedAt", Instant.now().toString());
    return deadFields;
  }

  static StreamJob toStreamJob(MapRecord<String, Object, Object> record) {
    Map<String, String> fields = new LinkedHashMap<>();
    String jobId = record.getId().getValue();
    int attempt = 1;
    for (Map.Entry<Object, Object> entry : record.getValue().entrySet()) {
      String k = String.valueOf(entry.getKey());
      String v = entry.getValue() == null ? "" : String.valueOf(entry.getValue());
      if (META_JOB_ID.equals(k)) {
        jobId = v;
      } else if (META_ATTEMPT.equals(k)) {
        attempt = parseAttempt(v);
      } else {
        fields.put(k, v);
      }
    }
    return new StreamJob(record.getId().getValue(), jobId, attempt, fields);
  }

  static boolean isBusyGroup(RuntimeException ex) {
    Throwable cur = ex;
    while (cur != null) {
      if (cur.getMessage() != null && cur.getMessage().contains("BUSYGROUP")) {
        return true;
      }
      cur = cur.getCause();
    }
    return false;
  }

  static String errorSummary(RuntimeException ex) {
    return ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
  }

  private static int parseAttempt(String raw) {
    try {
      return Math.max(1, Integer.parseInt(raw));
    } catch (NumberFormatException ex) {
      return 1;
    }
  }

  private static String truncate(String value, int maxLen) {
    return value.length() <= maxLen ? value : value.substring(0, maxLen);
  }
}
