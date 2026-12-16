package vn.hrmpig.calendar.internal.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.Test;
import vn.hrmpig.calendar.internal.service.FreeSlotFinder.Slot;

/** TASK-070 AC2 (FR-50): free slots of the same length nearest to the requested time. */
class FreeSlotFinderTest {

  private static final ZoneId VN = ZoneId.of("Asia/Ho_Chi_Minh");
  private static final Instant EARLY = vn(2026, 12, 17, 6, 0);

  @Test
  void suggestsTenToElevenWhenNineToTenIsTaken() {
    List<Slot> busy = List.of(slot(9, 0, 10, 0));

    List<Slot> found = FreeSlotFinder.suggest(at(9, 30), at(10, 30), busy, EARLY, 3);

    assertThat(found).first().isEqualTo(slot(10, 0, 11, 0));
    assertThat(found).hasSize(3).allSatisfy(s -> assertThat(overlaps(s, busy.get(0))).isFalse());
  }

  @Test
  void ordersByDistanceAndPrefersLaterOnTie() {
    List<Slot> busy = List.of(slot(9, 0, 10, 0));

    List<Slot> found = FreeSlotFinder.suggest(at(9, 0), at(10, 0), busy, EARLY, 3);

    assertThat(found).containsExactly(slot(10, 0, 11, 0), slot(8, 0, 9, 0), slot(10, 15, 11, 15));
  }

  @Test
  void staysInsideWorkingWindowAndSkipsThePast() {
    List<Slot> busy = List.of(slot(7, 0, 19, 0));
    Instant now = at(18, 50);

    List<Slot> found = FreeSlotFinder.suggest(at(18, 0), at(19, 0), busy, now, 3);

    assertThat(found).containsExactly(slot(19, 0, 20, 0));
  }

  @Test
  void returnsNothingWhenTheDayIsFull() {
    List<Slot> busy = List.of(slot(7, 0, 20, 0));

    assertThat(FreeSlotFinder.suggest(at(9, 0), at(10, 0), busy, EARLY, 3)).isEmpty();
  }

  @Test
  void backToBackBookingsDoNotOverlap() {
    List<Slot> busy = List.of(slot(9, 0, 10, 0), slot(11, 0, 12, 0));

    List<Slot> found = FreeSlotFinder.suggest(at(9, 30), at(10, 30), busy, EARLY, 1);

    assertThat(found).containsExactly(slot(10, 0, 11, 0));
  }

  private static boolean overlaps(Slot a, Slot b) {
    return a.startAt().isBefore(b.endAt()) && b.startAt().isBefore(a.endAt());
  }

  private static Slot slot(int h1, int m1, int h2, int m2) {
    return new Slot(at(h1, m1), at(h2, m2));
  }

  private static Instant at(int h, int m) {
    return vn(2026, 12, 17, h, m);
  }

  private static Instant vn(int y, int mo, int d, int h, int m) {
    return LocalDateTime.of(y, mo, d, h, m).atZone(VN).toInstant();
  }
}
