package vn.hrmpig.organization.internal.service.devseed;

import java.util.UUID;
import org.springframework.stereotype.Component;
import vn.hrmpig.organization.internal.dto.UnitRequest;
import vn.hrmpig.organization.internal.dto.UnitResponse;
import vn.hrmpig.organization.internal.service.UnitService;
import vn.hrmpig.shared.devseed.DevSeedContext;
import vn.hrmpig.shared.devseed.DevSeedOnly;
import vn.hrmpig.shared.devseed.DevSeedStep;

/**
 * Demo unit heads (TASK-026), once the demo employees exist: the director (admin account) heads the
 * company's first top-level unit and the demo manager heads the unit he leads, so the template
 * routes resolve to real people.
 */
@Component
@DevSeedOnly
class UnitHeadDevSeed implements DevSeedStep {

  private static final String DIRECTOR_PREFIX = "admin";

  private final UnitService units;

  UnitHeadDevSeed(UnitService units) {
    this.units = units;
  }

  @Override
  public int order() {
    return 40;
  }

  @Override
  public void seed(DevSeedContext context) {
    for (String company : context.companyCodes()) {
      UUID topUnit = context.unit(company, context.unitCodes(company).get(0));
      appoint(context, company, topUnit, context.accountHolder(company, DIRECTOR_PREFIX));
      appoint(
          context,
          company,
          context.managedUnit(company),
          context.accountHolder(company, DevSeedContext.MANAGER_PREFIX));
    }
  }

  private void appoint(DevSeedContext context, String company, UUID unitId, UUID headId) {
    UnitResponse unit =
        units.list(context.company(company)).stream()
            .filter(u -> u.id().equals(unitId))
            .findFirst()
            .orElseThrow();
    units.update(
        unitId,
        new UnitRequest(
            unit.code(), unit.name(), unit.type(), unit.parentId(), headId, unit.version()));
  }
}
