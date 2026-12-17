package vn.hrmpig.calendar.internal.entity;

/** Life cycle of a room booking (BR-33); PENDING and CONFIRMED hold the slot. */
public enum RoomBookingStatus {
  PENDING,
  CONFIRMED,
  REJECTED,
  CANCELLED;

  /** Whether a booking in this status still holds its room. */
  public boolean holdsSlot() {
    return this == PENDING || this == CONFIRMED;
  }
}
