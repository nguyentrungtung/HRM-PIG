package vn.hrmpig.organization.internal.service;

import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.organization.internal.entity.OrgGroup;
import vn.hrmpig.organization.internal.repository.GroupRepository;

/** Creates the installation's group on first start and answers {@link #groupId()} (Q1). */
@Service
@Order(Ordered.HIGHEST_PRECEDENCE)
@EnableConfigurationProperties(GroupService.GroupProperties.class)
public class GroupService implements OrganizationFacade, ApplicationRunner {

  private static final Logger LOG = LoggerFactory.getLogger(GroupService.class);

  private final GroupRepository groups;
  private final GroupProperties properties;
  private volatile UUID cachedGroupId;

  /** Wires the repository and the group settings. */
  public GroupService(GroupRepository groups, GroupProperties properties) {
    this.groups = groups;
    this.properties = properties;
  }

  @Override
  @Transactional
  public void run(ApplicationArguments args) {
    if (groups.findFirstByOrderByCreatedAtAsc().isEmpty()) {
      groups.save(new OrgGroup("GROUP", properties.groupName()));
      LOG.info("Group created");
    }
  }

  @Override
  @Transactional(readOnly = true)
  public UUID groupId() {
    UUID id = cachedGroupId;
    if (id == null) {
      id =
          groups
              .findFirstByOrderByCreatedAtAsc()
              .map(OrgGroup::getId)
              .orElseThrow(() -> new IllegalStateException("No group exists yet"));
      cachedGroupId = id;
    }
    return id;
  }

  /**
   * Group settings.
   *
   * @param groupName name of the group created on first start
   */
  @ConfigurationProperties("app.organization")
  public record GroupProperties(String groupName) {}
}
