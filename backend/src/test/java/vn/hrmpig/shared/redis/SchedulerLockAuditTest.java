package vn.hrmpig.shared.redis;

import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.domain.JavaModifier;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import java.util.HashSet;
import java.util.Set;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.junit.jupiter.api.Test;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Verifies every shared {@code @Scheduled} job carries a unique {@code @SchedulerLock} and every
 * cron job pins {@code Asia/Ho_Chi_Minh} (ADR-0005, ADR-0024).
 */
class SchedulerLockAuditTest {

  private static final String SSE_HEARTBEAT_CLASS =
      "vn.hrmpig.notification.internal.service.NotificationSseRegistry";
  private static final String SSE_HEARTBEAT_METHOD = "sendHeartbeats";

  @Test
  void everySharedScheduledJobHasUniqueShedLockAndVietnamCronZone() {
    JavaClasses classes =
        new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("vn.hrmpig");

    Set<String> lockNames = new HashSet<>();
    int lockedCount = 0;
    boolean sawSseHeartbeat = false;

    for (JavaClass javaClass : classes) {
      for (JavaMethod method : javaClass.getMethods()) {
        if (!method.isAnnotatedWith(Scheduled.class)) {
          continue;
        }
        if (SSE_HEARTBEAT_CLASS.equals(javaClass.getName())
            && SSE_HEARTBEAT_METHOD.equals(method.getName())) {
          sawSseHeartbeat = true;
          assertThat(method.isAnnotatedWith(SchedulerLock.class))
              .as("Local SSE heartbeat must stay unlocked (ADR-0024)")
              .isFalse();
          continue;
        }

        String location = javaClass.getSimpleName() + "#" + method.getName();
        assertThat(method.isAnnotatedWith(SchedulerLock.class))
            .as(location + " must declare @SchedulerLock")
            .isTrue();
        assertThat(javaClass.getModifiers())
            .as(javaClass.getSimpleName() + " must not be final for ShedLock proxy")
            .doesNotContain(JavaModifier.FINAL);
        assertThat(method.getModifiers())
            .as(location + " must be non-private and non-final for ShedLock proxy")
            .doesNotContain(JavaModifier.PRIVATE, JavaModifier.FINAL);
        SchedulerLock lock = method.getAnnotationOfType(SchedulerLock.class);
        assertThat(lock.name()).as(location + " lock name").isNotBlank();
        assertThat(lockNames.add(lock.name()))
            .as("Duplicate @SchedulerLock name: " + lock.name())
            .isTrue();
        lockedCount++;

        Scheduled scheduled = method.getAnnotationOfType(Scheduled.class);
        if (!scheduled.cron().isEmpty()) {
          assertThat(scheduled.zone())
              .as(location + " cron must specify Asia/Ho_Chi_Minh zone")
              .isEqualTo("Asia/Ho_Chi_Minh");
        }
      }
    }

    assertThat(sawSseHeartbeat).isTrue();
    assertThat(lockedCount).isGreaterThanOrEqualTo(13);
  }
}
