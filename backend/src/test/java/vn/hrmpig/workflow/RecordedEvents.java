package vn.hrmpig.workflow;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.springframework.context.event.EventListener;

/**
 * Collects the workflow events of a test (TASK-028). Spring's recorded application events are bound
 * to the test thread, but requests run on server threads, so a listener bean collects them.
 */
final class RecordedEvents {

  private final List<Object> events = new CopyOnWriteArrayList<>();

  @EventListener
  void on(RequestSubmitted event) {
    events.add(event);
  }

  @EventListener
  void on(RequestDecided event) {
    events.add(event);
  }

  @EventListener
  void on(RequestStepOverdue event) {
    events.add(event);
  }

  /** Events of the type recorded so far. */
  <T> List<T> of(Class<T> type) {
    return events.stream().filter(type::isInstance).map(type::cast).toList();
  }
}
