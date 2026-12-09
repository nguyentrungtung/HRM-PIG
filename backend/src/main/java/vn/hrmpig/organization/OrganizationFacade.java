package vn.hrmpig.organization;

import java.util.UUID;

/** What other modules may ask the organization module. */
public interface OrganizationFacade {

  /** The group of this installation (TASK-013 Q1: one group, many companies). */
  UUID groupId();
}
