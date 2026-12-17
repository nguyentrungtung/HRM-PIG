package vn.hrmpig.calendar;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import tools.jackson.databind.JsonNode;

/** TASK-070 AC10 (US-40): meeting room catalogue, permissions, unique names, tenant isolation. */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "app.crypto.argon2.memory-kib=1024",
      "app.crypto.argon2.iterations=1",
      "server.servlet.session.cookie.secure=false",
      "management.health.mail.enabled=false"
    })
class MeetingRoomIntegrationTest extends RoomBookingTestBase {

  @Test
  void hrCreatesUpdatesAndListsRooms() {
    final String roomId = createRoom("Họp 1", false);
    createRoom("VIP", true);

    JsonNode rooms =
        fx.read(firstStaffClient.get("/api/v1/companies/" + companyId + "/meeting-rooms"));
    assertThat(rooms).extracting(n -> n.get("name").asString()).containsExactly("Họp 1", "VIP");

    Map<String, Object> change = room("Họp 1A", false);
    change.put("capacity", 12);
    change.put("version", 0);
    HttpResponse<String> updated =
        hrClient.put("/api/v1/meeting-rooms/" + roomId, fx.write(change));
    assertThat(updated.statusCode()).as(updated.body()).isEqualTo(200);
    assertThat(fx.read(updated).get("capacity").asInt()).isEqualTo(12);
  }

  @Test
  void staffCannotManageRooms() {
    String roomId = createRoom("Họp 1", false);

    assertThat(
            firstStaffClient
                .post(
                    "/api/v1/companies/" + companyId + "/meeting-rooms",
                    fx.write(room("Họp 2", false)))
                .statusCode())
        .isEqualTo(403);
    assertThat(
            firstStaffClient
                .put("/api/v1/meeting-rooms/" + roomId, fx.write(room("Đổi tên", false)))
                .statusCode())
        .isEqualTo(403);
    assertThat(firstStaffClient.delete("/api/v1/meeting-rooms/" + roomId).statusCode())
        .isEqualTo(403);
  }

  @Test
  void rejectsDuplicateNameIgnoringCase() {
    createRoom("Họp 1", false);

    HttpResponse<String> dup =
        hrClient.post(
            "/api/v1/companies/" + companyId + "/meeting-rooms", fx.write(room("HỌP 1", false)));

    assertThat(dup.statusCode()).isEqualTo(409);
    assertThat(fx.read(dup).get("code").asString()).isEqualTo("CAL_ROOM_NAME_TAKEN");
  }

  @Test
  void validatesFields() {
    Map<String, Object> bad = room("", false);
    bad.put("capacity", 0);

    assertThat(
            hrClient
                .post("/api/v1/companies/" + companyId + "/meeting-rooms", fx.write(bad))
                .statusCode())
        .isEqualTo(400);
  }

  @Test
  void otherCompanyCannotSeeOrChangeRooms() {
    String roomId = createRoom("Họp 1", false);

    assertThat(otherHrClient.get("/api/v1/companies/" + companyId + "/meeting-rooms").statusCode())
        .isIn(403, 404);
    assertThat(
            otherHrClient
                .put("/api/v1/meeting-rooms/" + roomId, fx.write(room("Chiếm", false)))
                .statusCode())
        .isEqualTo(404);
  }

  @Test
  void deletingUsedRoomDeactivatesIt() {
    String used = createRoom("Họp 1", false);
    String unused = createRoom("Họp 2", false);
    HttpResponse<String> upcoming =
        book(firstStaffClient, used, at(9, 0), at(10, 0), List.of(staffB.id()));
    assertThat(upcoming.statusCode()).isEqualTo(201);
    String bookingId = fx.read(upcoming).get("id").asString();

    assertThat(hrClient.delete("/api/v1/meeting-rooms/" + used).statusCode()).isEqualTo(204);
    assertThat(
            fx.read(firstStaffClient.get("/api/v1/room-bookings/" + bookingId))
                .get("status")
                .asString())
        .as("upcoming booking of a deactivated room is cancelled")
        .isEqualTo("CANCELLED");
    assertThat(meetingsOn(secondStaffClient)).isEmpty();
    assertThat(hrClient.delete("/api/v1/meeting-rooms/" + unused).statusCode()).isEqualTo(204);

    JsonNode all =
        fx.read(
            hrClient.get("/api/v1/companies/" + companyId + "/meeting-rooms?includeInactive=true"));
    assertThat(all).hasSize(1);
    assertThat(all.get(0).get("active").asBoolean()).isFalse();
    assertThat(fx.read(hrClient.get("/api/v1/companies/" + companyId + "/meeting-rooms")))
        .isEmpty();
    HttpResponse<String> onInactive = book(firstStaffClient, used, at(11, 0), at(12, 0), List.of());
    assertThat(onInactive.statusCode()).isEqualTo(409);
    assertThat(fx.read(onInactive).get("code").asString()).isEqualTo("CAL_ROOM_INACTIVE");
  }
}
