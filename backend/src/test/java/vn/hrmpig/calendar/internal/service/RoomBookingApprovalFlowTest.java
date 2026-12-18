package vn.hrmpig.calendar.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.hrmpig.calendar.internal.entity.MeetingRoom;
import vn.hrmpig.calendar.internal.entity.RoomBooking;
import vn.hrmpig.calendar.internal.entity.RoomBookingStatus;
import vn.hrmpig.calendar.internal.repository.RoomBookingRepository;
import vn.hrmpig.workflow.RequestDecided;
import vn.hrmpig.workflow.WorkflowFacade;

/** Unit tests for {@link RoomBookingApprovalFlow} (TASK-094 TC-04). */
class RoomBookingApprovalFlowTest {

  private static final UUID GROUP = UUID.randomUUID();
  private static final UUID COMPANY = UUID.randomUUID();
  private static final UUID ACCOUNT = UUID.randomUUID();
  private static final UUID BOOKER_EMP = UUID.randomUUID();
  private static final UUID INVITEE = UUID.randomUUID();
  private static final Instant START = Instant.parse("2027-01-10T02:00:00Z");
  private static final Instant END = Instant.parse("2027-01-10T03:00:00Z");

  private final RoomBookingRepository bookings = mock(RoomBookingRepository.class);
  private final RoomBookingEventSync calendar = mock(RoomBookingEventSync.class);
  private final RoomBookingViewMapper views = mock(RoomBookingViewMapper.class);
  private final WorkflowFacade workflow = mock(WorkflowFacade.class);
  private final RoomBookingApprovalFlow flow =
      new RoomBookingApprovalFlow(bookings, calendar, views, workflow);

  @Test
  void routeConfirmsAndSyncsImmediatelyWhenWorkflowAutoApproves() {
    MeetingRoom room = room(true);
    RoomBooking booking = booking(room.getId(), RoomBookingStatus.PENDING);
    UUID reqId = UUID.randomUUID();
    when(workflow.submitSystemRequest(
            eq(COMPANY), eq(ACCOUNT), eq(RoomBookingApprovalFlow.TEMPLATE), anyMap()))
        .thenReturn(new WorkflowFacade.SubmittedRequest(reqId, true, List.of()));

    flow.route(booking, room, List.of(INVITEE));

    assertThat(booking.getStatus()).isEqualTo(RoomBookingStatus.CONFIRMED);
    assertThat(booking.getRequestId()).isEqualTo(reqId);
    verify(calendar).sync(booking, room, Set.of(INVITEE, BOOKER_EMP));
  }

  @Test
  void handleWorkflowDecisionAppliesAllOutcomesCorrectly() {
    MeetingRoom room = room(true);
    UUID reqId = UUID.randomUUID();

    // APPROVED -> confirms and syncs calendar
    RoomBooking approved = booking(room.getId(), RoomBookingStatus.PENDING);
    approved.awaitApproval(reqId);
    when(bookings.findByRequestId(reqId)).thenReturn(Optional.of(approved));
    when(views.loadRoom(room.getId())).thenReturn(room);
    when(views.inviteeIds(approved)).thenReturn(List.of(INVITEE));

    flow.handleWorkflowDecision(
        new RequestDecided(reqId, COMPANY, ACCOUNT, RequestDecided.Outcome.APPROVED, Set.of()));

    assertThat(approved.getStatus()).isEqualTo(RoomBookingStatus.CONFIRMED);
    verify(calendar).sync(approved, room, Set.of(INVITEE, BOOKER_EMP));
    verify(bookings).saveAndFlush(approved);

    // REJECTED -> records reason and frees slot without calendar sync
    UUID rejectReq = UUID.randomUUID();
    RoomBooking rejected = booking(room.getId(), RoomBookingStatus.PENDING);
    rejected.awaitApproval(rejectReq);
    when(bookings.findByRequestId(rejectReq)).thenReturn(Optional.of(rejected));
    when(workflow.requestInfo(rejectReq))
        .thenReturn(
            Optional.of(
                new WorkflowFacade.SystemRequestInfo(
                    rejectReq, "REJECTED", 1, "Phòng bảo trì", List.of())));

    flow.handleWorkflowDecision(
        new RequestDecided(rejectReq, COMPANY, ACCOUNT, RequestDecided.Outcome.REJECTED, Set.of()));

    assertThat(rejected.getStatus()).isEqualTo(RoomBookingStatus.REJECTED);
    assertThat(rejected.getRejectionReason()).isEqualTo("Phòng bảo trì");
    verify(bookings).saveAndFlush(rejected);

    // CANCELLED / REVOKED -> cancels and removes calendar event
    UUID revokeReq = UUID.randomUUID();
    RoomBooking revoked = booking(room.getId(), RoomBookingStatus.CONFIRMED);
    revoked.linkRequest(revokeReq);
    when(bookings.findByRequestId(revokeReq)).thenReturn(Optional.of(revoked));

    flow.handleWorkflowDecision(
        new RequestDecided(revokeReq, COMPANY, ACCOUNT, RequestDecided.Outcome.REVOKED, Set.of()));

    assertThat(revoked.getStatus()).isEqualTo(RoomBookingStatus.CANCELLED);
    verify(calendar).remove(revoked);
    verify(bookings).saveAndFlush(revoked);

    // STEP_APPROVED -> keeps PENDING untouched
    UUID stepReq = UUID.randomUUID();
    RoomBooking stillPending = booking(room.getId(), RoomBookingStatus.PENDING);
    stillPending.awaitApproval(stepReq);
    when(bookings.findByRequestId(stepReq)).thenReturn(Optional.of(stillPending));

    flow.handleWorkflowDecision(
        new RequestDecided(
            stepReq, COMPANY, ACCOUNT, RequestDecided.Outcome.STEP_APPROVED, Set.of()));

    assertThat(stillPending.getStatus()).isEqualTo(RoomBookingStatus.PENDING);
    verify(bookings, never()).saveAndFlush(stillPending);
  }

  @Test
  void applyRoutingConfirmsPendingBookingMovedToNonApprovalRoom() {
    MeetingRoom openRoom = room(false);
    RoomBooking pending = booking(openRoom.getId(), RoomBookingStatus.PENDING);
    UUID oldReq = UUID.randomUUID();
    pending.awaitApproval(oldReq);

    flow.applyRouting(pending, openRoom, List.of(INVITEE), true);

    verify(workflow).cancelSystemRequest(oldReq, ACCOUNT);
    assertThat(pending.getStatus()).isEqualTo(RoomBookingStatus.CONFIRMED);
    assertThat(pending.getRequestId()).isNull();
    verify(calendar).sync(pending, openRoom, Set.of(INVITEE, BOOKER_EMP));
    verify(workflow, never()).submitSystemRequest(any(), any(), any(), any());
  }

  private static MeetingRoom room(boolean requiresApproval) {
    return new MeetingRoom(
        GROUP, COMPANY, new MeetingRoom.Details("Phòng A", 10, null, null, requiresApproval, true));
  }

  private static RoomBooking booking(UUID roomId, RoomBookingStatus status) {
    return new RoomBooking(
        GROUP,
        COMPANY,
        ACCOUNT,
        BOOKER_EMP,
        new RoomBooking.Details(roomId, "Họp nhóm", null, START, END),
        status);
  }
}
