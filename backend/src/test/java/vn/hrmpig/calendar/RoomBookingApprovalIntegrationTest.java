package vn.hrmpig.calendar;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import tools.jackson.databind.JsonNode;

/** TASK-070 AC4–AC7 (US-41, BR-33, BR-11): rooms that need approval. */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "app.crypto.argon2.memory-kib=1024",
      "app.crypto.argon2.iterations=1",
      "server.servlet.session.cookie.secure=false",
      "management.health.mail.enabled=false"
    })
class RoomBookingApprovalIntegrationTest extends RoomBookingTestBase {

  @Test
  void pendingHoldsSlotAndNotifiesApprover() {
    String vip = createRoom("VIP", true);

    HttpResponse<String> created =
        book(firstStaffClient, vip, at(14, 0), at(15, 0), List.of(staffB.id()));

    assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
    JsonNode booking = fx.read(created);
    assertThat(booking.get("status").asString()).isEqualTo("PENDING");
    assertThat(booking.get("requestId").isNull()).isFalse();
    assertThat(meetingsOn(secondStaffClient)).as("attendees see it only once confirmed").isEmpty();
    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(() ->
            assertThat(notificationsOf(managerClient))
                .extracting(n -> n.get("kind").asString())
                .contains("REQUEST_ASSIGNED"));
    JsonNode schedule =
        fx.read(
            secondStaffClient.get(
                "/api/v1/companies/" + companyId + "/meeting-rooms/schedule?date=" + day));
    assertThat(schedule.get("bookings").get(0).get("status").asString()).isEqualTo("PENDING");
  }

  @Test
  void pendingBlocksOverlap() {
    String vip = createRoom("VIP", true);
    assertThat(book(firstStaffClient, vip, at(14, 0), at(15, 0), List.of()).statusCode())
        .isEqualTo(201);

    HttpResponse<String> clash = book(secondStaffClient, vip, at(14, 30), at(15, 30), List.of());

    assertThat(clash.statusCode()).isEqualTo(409);
    assertThat(fx.read(clash).get("code").asString()).isEqualTo("CAL_BOOKING_CONFLICT");
  }

  @Test
  void rejectionFreesSlotWithReason() {
    String vip = createRoom("VIP", true);
    JsonNode booking = fx.read(book(firstStaffClient, vip, at(14, 0), at(15, 0), List.of()));
    String id = booking.get("id").asString();
    String requestId = booking.get("requestId").asString();

    assertThat(
            managerClient
                .post(
                    "/api/v1/requests/" + requestId + "/reject",
                    fx.write(Map.of("reason", "Phòng dành cho khách")))
                .statusCode())
        .isEqualTo(200);

    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> {
          JsonNode after = fx.read(firstStaffClient.get("/api/v1/room-bookings/" + id));
          assertThat(after.get("status").asString()).isEqualTo("REJECTED");
          assertThat(after.get("rejectionReason").asString()).isEqualTo("Phòng dành cho khách");
          assertThat(notificationsOf(firstStaffClient))
              .anySatisfy(n -> {
                assertThat(n.get("kind").asString()).isEqualTo("REQUEST_REJECTED");
                assertThat(n.get("body").asString()).contains("Phòng dành cho khách");
              });
        });
    assertThat(book(secondStaffClient, vip, at(14, 0), at(15, 0), List.of()).statusCode())
        .as("slot freed")
        .isEqualTo(201);
  }

  @Test
  void approvalConfirmsAndCreatesEvent() {
    String vip = createRoom("VIP", true);
    JsonNode booking =
        fx.read(book(firstStaffClient, vip, at(14, 0), at(15, 0), List.of(staffB.id())));
    String id = booking.get("id").asString();

    assertThat(
            managerClient
                .post("/api/v1/requests/" + booking.get("requestId").asString() + "/approve", "{}")
                .statusCode())
        .isEqualTo(200);

    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> {
          assertThat(
                  fx.read(firstStaffClient.get("/api/v1/room-bookings/" + id))
                      .get("status")
                      .asString())
              .isEqualTo("CONFIRMED");
          assertThat(meetingsOn(secondStaffClient)).hasSize(1);
        });
  }

  @Test
  void rescheduleReentersApproval() {
    String vip = createRoom("VIP", true);
    JsonNode booking = fx.read(book(firstStaffClient, vip, at(14, 0), at(15, 0), List.of()));
    String id = booking.get("id").asString();
    String firstRequest = booking.get("requestId").asString();
    managerClient.post("/api/v1/requests/" + firstRequest + "/approve", "{}");
    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(() ->
            assertThat(
                    fx.read(firstStaffClient.get("/api/v1/room-bookings/" + id))
                        .get("status")
                        .asString())
                .isEqualTo("CONFIRMED"));
    long version =
        fx.read(firstStaffClient.get("/api/v1/room-bookings/" + id)).get("version").asLong();

    HttpResponse<String> moved =
        firstStaffClient.put(
            "/api/v1/room-bookings/" + id,
            fx.write(booking(vip, "Họp dự án", at(16, 0), at(17, 0), List.of(), version)));

    assertThat(moved.statusCode()).as(moved.body()).isEqualTo(200);
    JsonNode after = fx.read(moved);
    assertThat(after.get("status").asString()).isEqualTo("PENDING");
    assertThat(after.get("requestId").asString()).isNotEqualTo(firstRequest);
  }

  @Test
  void cancellingPendingBookingCancelsRequest() {
    String vip = createRoom("VIP", true);
    JsonNode booking = fx.read(book(firstStaffClient, vip, at(14, 0), at(15, 0), List.of()));
    String id = booking.get("id").asString();
    String requestId = booking.get("requestId").asString();

    assertThat(firstStaffClient.post("/api/v1/room-bookings/" + id + "/cancel", "{}").statusCode())
        .isEqualTo(200);

    JsonNode request = fx.read(firstStaffClient.get("/api/v1/requests/" + requestId));
    assertThat(request.get("status").asString()).isEqualTo("CANCELLED");
    assertThat(book(secondStaffClient, vip, at(14, 0), at(15, 0), List.of()).statusCode())
        .isEqualTo(201);
  }

  @Test
  void movingPendingBookingToRoomWithoutApprovalConfirmsIt() {
    String vip = createRoom("VIP", true);
    String plain = createRoom("Họp 1", false);
    JsonNode booking =
        fx.read(book(firstStaffClient, vip, at(14, 0), at(15, 0), List.of(staffB.id())));
    String id = booking.get("id").asString();
    String requestId = booking.get("requestId").asString();

    HttpResponse<String> moved =
        firstStaffClient.put(
            "/api/v1/room-bookings/" + id,
            fx.write(
                booking(
                    plain,
                    "Họp dự án",
                    at(14, 0),
                    at(15, 0),
                    List.of(staffB.id()),
                    booking.get("version").asLong())));

    assertThat(moved.statusCode()).as(moved.body()).isEqualTo(200);
    assertThat(fx.read(moved).get("status").asString()).isEqualTo("CONFIRMED");
    assertThat(
            fx.read(firstStaffClient.get("/api/v1/requests/" + requestId)).get("status").asString())
        .isEqualTo("CANCELLED");
    assertThat(meetingsOn(secondStaffClient)).hasSize(1);
  }

  @Test
  void deactivatingRoomCancelsUpcomingBookingsAndRequests() {
    String vip = createRoom("VIP", true);
    JsonNode booking = fx.read(book(firstStaffClient, vip, at(14, 0), at(15, 0), List.of()));
    final String id = booking.get("id").asString();
    final String requestId = booking.get("requestId").asString();
    JsonNode room =
        fx.read(hrClient.get("/api/v1/companies/" + companyId + "/meeting-rooms")).get(0);
    Map<String, Object> body = room("VIP", true);
    body.put("active", false);
    body.put("version", room.get("version").asLong());

    HttpResponse<String> updated = hrClient.put("/api/v1/meeting-rooms/" + vip, fx.write(body));

    assertThat(updated.statusCode()).as(updated.body()).isEqualTo(200);
    assertThat(
            fx.read(firstStaffClient.get("/api/v1/room-bookings/" + id)).get("status").asString())
        .isEqualTo("CANCELLED");
    assertThat(
            fx.read(firstStaffClient.get("/api/v1/requests/" + requestId)).get("status").asString())
        .isEqualTo("CANCELLED");
  }
}
