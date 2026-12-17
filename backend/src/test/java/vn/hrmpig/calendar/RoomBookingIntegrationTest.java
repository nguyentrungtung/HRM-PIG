package vn.hrmpig.calendar;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import tools.jackson.databind.JsonNode;

/** TASK-070 AC1–AC3, AC7–AC9 (US-40, UC-24, BR-33): booking rooms without approval. */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "app.crypto.argon2.memory-kib=1024",
      "app.crypto.argon2.iterations=1",
      "server.servlet.session.cookie.secure=false",
      "management.health.mail.enabled=false"
    })
class RoomBookingIntegrationTest extends RoomBookingTestBase {

  @Test
  void confirmsFreeSlotAndShowsOnAttendeeCalendars() {
    String roomId = createRoom("Họp 1", false);

    HttpResponse<String> created =
        book(hrClient, roomId, at(9, 0), at(10, 0), List.of(staffA.id(), staffB.id()));

    assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
    JsonNode booking = fx.read(created);
    assertThat(booking.get("status").asString()).isEqualTo("CONFIRMED");
    assertThat(booking.get("roomName").asString()).isEqualTo("Họp 1");
    assertThat(booking.get("attendees")).hasSize(2);
    for (var client : List.of(firstStaffClient, secondStaffClient, hrClient)) {
      JsonNode items = meetingsOn(client);
      assertThat(items).hasSize(1);
      assertThat(items.get(0).get("sourceType").asString()).isEqualTo("MEETING");
      assertThat(items.get(0).get("startAt").asString()).isEqualTo(at(9, 0).toString());
      assertThat(items.get(0).get("location").asString()).isEqualTo("Họp 1");
      assertThat(items.get(0).get("referenceId").asString())
          .isEqualTo(booking.get("id").asString());
    }
    assertThat(meetingsOn(managerClient)).isEmpty();
  }

  @Test
  void rejectsOverlapWithSuggestion() {
    String roomId = createRoom("Họp 1", false);
    assertThat(book(firstStaffClient, roomId, at(9, 0), at(10, 0), List.of()).statusCode())
        .isEqualTo(201);

    HttpResponse<String> clash = book(secondStaffClient, roomId, at(9, 30), at(10, 30), List.of());

    assertThat(clash.statusCode()).as(clash.body()).isEqualTo(409);
    JsonNode problem = fx.read(clash);
    assertThat(problem.get("code").asString()).isEqualTo("CAL_BOOKING_CONFLICT");
    assertThat(problem.get("suggestions").get(0).get("startAt").asString())
        .isEqualTo(at(10, 0).toString());
    assertThat(problem.get("suggestions").get(0).get("endAt").asString())
        .isEqualTo(at(11, 0).toString());
    assertThat(book(secondStaffClient, roomId, at(10, 0), at(11, 0), List.of()).statusCode())
        .as("back-to-back is not an overlap")
        .isEqualTo(201);
  }

  @Test
  void rejectsNonQuarterSlot() {
    String roomId = createRoom("Họp 1", false);

    HttpResponse<String> odd = book(firstStaffClient, roomId, at(9, 10), at(9, 40), List.of());

    assertThat(odd.statusCode()).isEqualTo(400);
    assertThat(fx.read(odd).get("code").asString()).isEqualTo("CAL_BOOKING_INVALID_SLOT");
  }

  @Test
  void rejectsSlotInThePast() {
    String roomId = createRoom("Họp 1", false);
    day = java.time.LocalDate.now(VN).minusDays(1);

    HttpResponse<String> past = book(firstStaffClient, roomId, at(9, 0), at(10, 0), List.of());

    assertThat(past.statusCode()).isEqualTo(400);
    assertThat(fx.read(past).get("code").asString()).isEqualTo("CAL_BOOKING_INVALID_SLOT");
  }

  @Test
  void otherStaffCannotChangeOrCancelBooking() {
    String roomId = createRoom("Họp 1", false);
    JsonNode booking = fx.read(book(firstStaffClient, roomId, at(9, 0), at(10, 0), List.of()));
    String id = booking.get("id").asString();
    long version = booking.get("version").asLong();

    HttpResponse<String> changed =
        secondStaffClient.put(
            "/api/v1/room-bookings/" + id,
            fx.write(booking(roomId, "Chiếm phòng", at(9, 0), at(10, 0), List.of(), version)));
    HttpResponse<String> cancelled =
        secondStaffClient.post("/api/v1/room-bookings/" + id + "/cancel", "{}");

    assertThat(changed.statusCode()).as(changed.body()).isEqualTo(403);
    assertThat(cancelled.statusCode()).as(cancelled.body()).isEqualTo(403);
    assertThat(
            fx.read(firstStaffClient.get("/api/v1/room-bookings/" + id)).get("status").asString())
        .isEqualTo("CONFIRMED");
  }

  @Test
  void rejectsMoreThanNinetyDaysAhead() {
    String roomId = createRoom("Họp 1", false);
    day = java.time.LocalDate.now(VN).plusDays(91);

    HttpResponse<String> far = book(firstStaffClient, roomId, at(9, 0), at(10, 0), List.of());

    assertThat(far.statusCode()).isEqualTo(400);
    assertThat(fx.read(far).get("code").asString()).isEqualTo("CAL_BOOKING_INVALID_SLOT");
  }

  @Test
  void rejectsAttendeeFromAnotherCompany() {
    String roomId = createRoom("Họp 1", false);
    String stranger =
        fx.newPerson(otherCompanyId, fx.newUnit(otherCompanyId, "X"), "Người lạ", "Nhân viên", true)
            .id();

    assertThat(book(firstStaffClient, roomId, at(9, 0), at(10, 0), List.of(stranger)).statusCode())
        .isEqualTo(422);
  }

  @Test
  void rescheduleAndCancelUpdateCalendar() {
    String roomId = createRoom("Họp 1", false);
    JsonNode booking =
        fx.read(book(firstStaffClient, roomId, at(9, 0), at(10, 0), List.of(staffB.id())));
    String id = booking.get("id").asString();

    HttpResponse<String> moved =
        firstStaffClient.put(
            "/api/v1/room-bookings/" + id,
            fx.write(
                booking(
                    roomId,
                    "Họp dự án (dời)",
                    at(11, 0),
                    at(12, 0),
                    List.of(staffB.id()),
                    booking.get("version").asLong())));
    assertThat(moved.statusCode()).as(moved.body()).isEqualTo(200);
    assertThat(fx.read(moved).get("status").asString()).isEqualTo("CONFIRMED");
    JsonNode otherItems = meetingsOn(secondStaffClient);
    assertThat(otherItems).hasSize(1);
    assertThat(otherItems.get(0).get("startAt").asString()).isEqualTo(at(11, 0).toString());
    assertThat(otherItems.get(0).get("title").asString()).isEqualTo("Họp dự án (dời)");
    assertThat(book(hrClient, roomId, at(9, 0), at(10, 0), List.of()).statusCode())
        .as("old slot is free again")
        .isEqualTo(201);

    assertThat(secondStaffClient.post("/api/v1/room-bookings/" + id + "/cancel", "{}").statusCode())
        .as("an attendee cannot cancel")
        .isEqualTo(403);
    HttpResponse<String> cancelled =
        firstStaffClient.post("/api/v1/room-bookings/" + id + "/cancel", "{}");
    assertThat(cancelled.statusCode()).as(cancelled.body()).isEqualTo(200);
    assertThat(fx.read(cancelled).get("status").asString()).isEqualTo("CANCELLED");
    assertThat(meetingsOn(secondStaffClient)).isEmpty();
    assertThat(book(hrClient, roomId, at(11, 0), at(12, 0), List.of()).statusCode()).isEqualTo(201);
    assertThat(firstStaffClient.post("/api/v1/room-bookings/" + id + "/cancel", "{}").statusCode())
        .isEqualTo(409);
  }

  @Test
  void hrMayCancelAnyBooking() {
    String roomId = createRoom("Họp 1", false);
    String id =
        fx.read(book(firstStaffClient, roomId, at(9, 0), at(10, 0), List.of()))
            .get("id")
            .asString();

    assertThat(hrClient.post("/api/v1/room-bookings/" + id + "/cancel", "{}").statusCode())
        .isEqualTo(200);
  }

  @Test
  void linkedEventNotEditableDirectly() {
    String roomId = createRoom("Họp 1", false);
    book(firstStaffClient, roomId, at(9, 0), at(10, 0), List.of(staffB.id()));
    String eventId = meetingsOn(hrClient).get(0).get("eventId").asString();

    HttpResponse<String> deleted = hrClient.delete("/api/v1/calendar/events/" + eventId);

    assertThat(deleted.statusCode()).isEqualTo(409);
    assertThat(fx.read(deleted).get("code").asString()).isEqualTo("CAL_EVENT_MANAGED_BY_BOOKING");
  }

  @Test
  void scheduleShowsLiveBookingsOfTheDay() {
    String roomId = createRoom("Họp 1", false);
    book(firstStaffClient, roomId, at(9, 0), at(10, 0), List.of());

    JsonNode schedule =
        fx.read(
            secondStaffClient.get(
                "/api/v1/companies/" + companyId + "/meeting-rooms/schedule?date=" + day));

    assertThat(schedule.get("rooms")).hasSize(1);
    assertThat(schedule.get("bookings")).hasSize(1);
    JsonNode b = schedule.get("bookings").get(0);
    assertThat(b.get("bookerName").asString()).isEqualTo("Trần Nhân Viên A");
    assertThat(b.get("mine").asBoolean()).isFalse();
    JsonNode mine =
        fx.read(firstStaffClient.get("/api/v1/companies/" + companyId + "/room-bookings/mine"));
    assertThat(mine).hasSize(1);
  }

  @Test
  void otherCompanyCannotReadBooking() {
    String roomId = createRoom("Họp 1", false);
    String id =
        fx.read(book(firstStaffClient, roomId, at(9, 0), at(10, 0), List.of()))
            .get("id")
            .asString();

    assertThat(otherHrClient.get("/api/v1/room-bookings/" + id).statusCode()).isEqualTo(404);
    assertThat(otherHrClient.post("/api/v1/room-bookings/" + id + "/cancel", "{}").statusCode())
        .isEqualTo(404);
  }

  @Test
  void concurrentOverlapOnlyOneWins() throws Exception {
    String roomId = createRoom("Họp 1", false);
    ExecutorService pool = Executors.newFixedThreadPool(2);
    try {
      for (int round = 0; round < 5; round++) {
        int startHour = 8 + round * 2;
        Map<String, Object> first =
            booking(roomId, "A-" + round, at(startHour, 0), at(startHour + 1, 0), List.of(), null);
        Map<String, Object> second =
            booking(
                roomId, "B-" + round, at(startHour, 30), at(startHour + 1, 30), List.of(), null);
        List<HttpResponse<String>> responses =
            runConcurrently(
                pool,
                () ->
                    firstStaffClient.post(
                        "/api/v1/companies/" + companyId + "/room-bookings", fx.write(first)),
                () ->
                    secondStaffClient.post(
                        "/api/v1/companies/" + companyId + "/room-bookings", fx.write(second)));
        assertThat(responses)
            .extracting(HttpResponse::statusCode)
            .containsExactlyInAnyOrder(201, 409);
        HttpResponse<String> loser =
            responses.stream().filter(r -> r.statusCode() == 409).findFirst().orElseThrow();
        JsonNode problem = fx.read(loser);
        assertThat(problem.get("code").asString()).isEqualTo("CAL_BOOKING_CONFLICT");
        assertThat(problem.get("suggestions")).isNotEmpty();
      }
    } finally {
      pool.shutdownNow();
    }
  }

  @Test
  void concurrentMoveToSameSlotOnlyOneWins() throws Exception {
    String roomId = createRoom("Họp 1", false);
    JsonNode bookingA = fx.read(book(firstStaffClient, roomId, at(8, 0), at(9, 0), List.of()));
    JsonNode bookingB = fx.read(book(secondStaffClient, roomId, at(10, 0), at(11, 0), List.of()));
    String idA = bookingA.get("id").asString();
    String idB = bookingB.get("id").asString();
    Map<String, Object> moveA =
        booking(
            roomId, "Move A", at(14, 0), at(15, 0), List.of(), bookingA.get("version").asLong());
    Map<String, Object> moveB =
        booking(
            roomId, "Move B", at(14, 30), at(15, 30), List.of(), bookingB.get("version").asLong());
    ExecutorService pool = Executors.newFixedThreadPool(2);
    try {
      List<HttpResponse<String>> responses =
          runConcurrently(
              pool,
              () -> firstStaffClient.put("/api/v1/room-bookings/" + idA, fx.write(moveA)),
              () -> secondStaffClient.put("/api/v1/room-bookings/" + idB, fx.write(moveB)));
      assertThat(responses)
          .extracting(HttpResponse::statusCode)
          .containsExactlyInAnyOrder(200, 409);
      HttpResponse<String> loser =
          responses.stream().filter(r -> r.statusCode() == 409).findFirst().orElseThrow();
      JsonNode problem = fx.read(loser);
      assertThat(problem.get("code").asString()).isEqualTo("CAL_BOOKING_CONFLICT");
      assertThat(problem.get("suggestions")).isNotEmpty();
    } finally {
      pool.shutdownNow();
    }
  }

  @Test
  void concurrentCrossRoomSwapDoesNotDeadlock() throws Exception {
    String roomA = createRoom("Họp 1", false);
    String roomB = createRoom("Họp 2", false);
    JsonNode bookingA = fx.read(book(firstStaffClient, roomA, at(8, 0), at(9, 0), List.of()));
    JsonNode bookingB = fx.read(book(secondStaffClient, roomB, at(8, 0), at(9, 0), List.of()));
    String idA = bookingA.get("id").asString();
    String idB = bookingB.get("id").asString();
    long versionA = bookingA.get("version").asLong();
    long versionB = bookingB.get("version").asLong();
    String currentRoomA = roomA;
    String currentRoomB = roomB;
    ExecutorService pool = Executors.newFixedThreadPool(2);
    try {
      for (int round = 0; round < 3; round++) {
        String targetA = currentRoomB;
        String targetB = currentRoomA;
        int startHour = 10 + round * 2;
        Map<String, Object> swapA =
            booking(
                targetA,
                "Swap A-" + round,
                at(startHour, 0),
                at(startHour + 1, 0),
                List.of(),
                versionA);
        Map<String, Object> swapB =
            booking(
                targetB,
                "Swap B-" + round,
                at(startHour, 0),
                at(startHour + 1, 0),
                List.of(),
                versionB);
        List<HttpResponse<String>> responses =
            runConcurrently(
                pool,
                () -> firstStaffClient.put("/api/v1/room-bookings/" + idA, fx.write(swapA)),
                () -> secondStaffClient.put("/api/v1/room-bookings/" + idB, fx.write(swapB)));
        assertThat(responses).extracting(HttpResponse::statusCode).containsExactly(200, 200);
        versionA = fx.read(responses.get(0)).get("version").asLong();
        versionB = fx.read(responses.get(1)).get("version").asLong();
        currentRoomA = targetA;
        currentRoomB = targetB;
      }
    } finally {
      pool.shutdownNow();
    }
  }

  private static List<HttpResponse<String>> runConcurrently(
      ExecutorService pool,
      Callable<HttpResponse<String>> first,
      Callable<HttpResponse<String>> second)
      throws Exception {
    CountDownLatch ready = new CountDownLatch(2);
    CountDownLatch go = new CountDownLatch(1);
    List<Callable<HttpResponse<String>>> tasks =
        List.of(
            () -> {
              ready.countDown();
              go.await();
              return first.call();
            },
            () -> {
              ready.countDown();
              go.await();
              return second.call();
            });
    List<Future<HttpResponse<String>>> futures = new ArrayList<>(2);
    for (Callable<HttpResponse<String>> task : tasks) {
      futures.add(pool.submit(task));
    }
    assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
    go.countDown();
    List<HttpResponse<String>> results = new ArrayList<>(2);
    for (Future<HttpResponse<String>> future : futures) {
      results.add(future.get(30, TimeUnit.SECONDS));
    }
    return results;
  }
}
