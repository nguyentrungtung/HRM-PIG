package vn.hrmpig.calendar.internal.service;

import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.calendar.internal.entity.MeetingRoom;
import vn.hrmpig.calendar.internal.entity.RoomBooking;
import vn.hrmpig.calendar.internal.entity.RoomBookingStatus;
import vn.hrmpig.calendar.internal.repository.RoomBookingRepository;
import vn.hrmpig.workflow.RequestDecided;
import vn.hrmpig.workflow.WorkflowFacade;

/** Routes approval-required room bookings through workflow and applies final decisions (US-41). */
@Service
class RoomBookingApprovalFlow {

  static final String TEMPLATE = "MEETING_ROOM_BOOKING";
  private static final DateTimeFormatter SLOT_FORMAT =
      DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm").withZone(RecurrenceExpander.VN_ZONE);
  private static final DateTimeFormatter TIME_FORMAT =
      DateTimeFormatter.ofPattern("HH:mm").withZone(RecurrenceExpander.VN_ZONE);

  private final RoomBookingRepository bookings;
  private final RoomBookingEventSync calendar;
  private final RoomBookingViewMapper views;
  private final WorkflowFacade workflow;

  RoomBookingApprovalFlow(
      RoomBookingRepository bookings,
      RoomBookingEventSync calendar,
      RoomBookingViewMapper views,
      WorkflowFacade workflow) {
    this.bookings = bookings;
    this.calendar = calendar;
    this.views = views;
    this.workflow = workflow;
  }

  /** Submits the booking to workflow and confirms immediately if the route has no steps. */
  void route(RoomBooking booking, MeetingRoom room, List<UUID> invitees) {
    WorkflowFacade.SubmittedRequest submitted =
        workflow.submitSystemRequest(
            booking.getCompanyId(),
            booking.getBookerAccountId(),
            TEMPLATE,
            Map.of(
                "room", room.getName(),
                "title", booking.getTitle(),
                "slot",
                    SLOT_FORMAT.format(booking.getStartAt())
                        + " – "
                        + TIME_FORMAT.format(booking.getEndAt())));
    booking.awaitApproval(submitted.requestId());
    if (submitted.approvedImmediately()) {
      booking.confirm();
      calendar.sync(booking, room, RoomBookingViewMapper.eventEmployees(booking, invitees));
    }
  }

  /** Re-routes, confirms or re-syncs a changed booking depending on its room and move. */
  void applyRouting(RoomBooking booking, MeetingRoom room, List<UUID> invitees, boolean moved) {
    if (room.isRequiresApproval() && moved) {
      cancelOpenRequest(booking);
      calendar.remove(booking);
      route(booking, room, invitees);
    } else if (!room.isRequiresApproval() && booking.getStatus() == RoomBookingStatus.PENDING) {
      cancelOpenRequest(booking);
      booking.confirmWithoutApproval();
      calendar.sync(booking, room, RoomBookingViewMapper.eventEmployees(booking, invitees));
    } else if (booking.getStatus() == RoomBookingStatus.CONFIRMED) {
      calendar.sync(booking, room, RoomBookingViewMapper.eventEmployees(booking, invitees));
    }
  }

  /** Cancels the linked workflow request if the booking is still awaiting approval. */
  void cancelOpenRequest(RoomBooking booking) {
    if (booking.getStatus() == RoomBookingStatus.PENDING && booking.getRequestId() != null) {
      workflow.cancelSystemRequest(booking.getRequestId(), booking.getBookerAccountId());
    }
  }

  /**
   * Applies a final workflow decision to the booking routed through it (US-41 AC1, AC3). Runs in
   * the listener transaction; ignores other request types and decisions already applied.
   */
  @Transactional
  public void handleWorkflowDecision(RequestDecided event) {
    bookings
        .findByRequestId(event.requestId())
        .ifPresent(booking -> applyDecision(booking, event.outcome()));
  }

  private void applyDecision(RoomBooking booking, RequestDecided.Outcome outcome) {
    switch (outcome) {
      case APPROVED -> confirmIfPending(booking);
      case REJECTED -> rejectIfPending(booking);
      case CANCELLED, REVOKED -> cancelIfLive(booking);
      default -> {
        // STEP_APPROVED: the request goes on; the slot stays held.
      }
    }
  }

  private void confirmIfPending(RoomBooking booking) {
    if (booking.getStatus() == RoomBookingStatus.PENDING) {
      booking.confirm();
      calendar.sync(
          booking,
          views.loadRoom(booking.getRoomId()),
          RoomBookingViewMapper.eventEmployees(booking, views.inviteeIds(booking)));
      bookings.saveAndFlush(booking);
    }
  }

  private void rejectIfPending(RoomBooking booking) {
    if (booking.getStatus() == RoomBookingStatus.PENDING) {
      String reason =
          workflow
              .requestInfo(booking.getRequestId())
              .map(WorkflowFacade.SystemRequestInfo::rejectionReason)
              .orElse(null);
      booking.reject(reason);
      bookings.saveAndFlush(booking);
    }
  }

  private void cancelIfLive(RoomBooking booking) {
    if (booking.getStatus().holdsSlot()) {
      booking.cancel();
      calendar.remove(booking);
      bookings.saveAndFlush(booking);
    }
  }
}
