package vn.hrmpig.asset.internal.service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Locale;
import java.util.UUID;
import org.springframework.stereotype.Component;
import vn.hrmpig.asset.internal.entity.Asset;
import vn.hrmpig.asset.internal.entity.AssetDetails;
import vn.hrmpig.asset.internal.entity.AssetEvent;
import vn.hrmpig.asset.internal.entity.AssetEventAction;
import vn.hrmpig.asset.internal.entity.AssetStatus;
import vn.hrmpig.asset.internal.entity.AssetType;
import vn.hrmpig.asset.internal.repository.AssetEventRepository;
import vn.hrmpig.asset.internal.repository.AssetRepository;
import vn.hrmpig.asset.internal.repository.AssetTypeRepository;
import vn.hrmpig.identity.IdentityFacade;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.devseed.DevSeedContext;
import vn.hrmpig.shared.devseed.DevSeedOnly;
import vn.hrmpig.shared.devseed.DevSeedStep;

/**
 * Demo assets (TASK-060): per company the types Laptop (LT), Màn hình (MH), Máy chiếu (MC); a
 * laptop and a screen held by the demo staff member, a spare laptop in stock and a projector in the
 * managed unit's meeting room. Each event is logged as done by the company's demo HR account.
 */
@Component
@DevSeedOnly
class AssetDevSeed implements DevSeedStep {

  private final AssetTypeRepository types;
  private final AssetRepository assets;
  private final AssetEventRepository events;
  private final OrganizationFacade orgs;
  private final IdentityFacade identity;
  private final Clock clock;

  AssetDevSeed(
      AssetTypeRepository types,
      AssetRepository assets,
      AssetEventRepository events,
      OrganizationFacade orgs,
      IdentityFacade identity,
      Clock clock) {
    this.types = types;
    this.assets = assets;
    this.events = events;
    this.orgs = orgs;
    this.identity = identity;
    this.clock = clock;
  }

  @Override
  public int order() {
    return 55;
  }

  @Override
  public void seed(DevSeedContext context) {
    final UUID groupId = orgs.groupId();
    final LocalDate since = LocalDate.now(clock).withDayOfMonth(1);
    for (String company : context.companyCodes()) {
      String hrEmail = DevSeedContext.accountEmail("hr", company);
      UUID hr = identity.accountIdByEmail(hrEmail).orElse(null);
      if (hr == null) {
        continue;
      }
      Actor actor = new Actor(hr, hrEmail, since);
      UUID companyId = context.company(company);
      final AssetType laptop = types.save(new AssetType(groupId, companyId, "Laptop", "LT"));
      final AssetType screen = types.save(new AssetType(groupId, companyId, "Màn hình", "MH"));
      final AssetType projector = types.save(new AssetType(groupId, companyId, "Máy chiếu", "MC"));
      UUID staff = context.accountHolder(company, DevSeedContext.STAFF_PREFIX);

      Asset held = create(actor, laptop, "Laptop Dell Latitude 5440", "DL5440-001", 22_000_000L);
      place(actor, held, staff, null, null);
      create(actor, laptop, "Laptop Dell Latitude 5440", "DL5440-002", 22_000_000L);
      Asset monitor = create(actor, screen, "Màn hình LG 27 inch", "LG27-001", 4_500_000L);
      place(actor, monitor, staff, null, null);
      Asset beamer = create(actor, projector, "Máy chiếu Epson EB-X51", "EBX51-001", 12_000_000L);
      place(actor, beamer, null, context.managedUnit(company), "Phòng họp tầng 3");
    }
  }

  private Asset create(Actor actor, AssetType type, String name, String serial, long value) {
    String code = String.format(Locale.ROOT, "%s-%04d", type.getCodePrefix(), type.takeNextSeq());
    types.save(type);
    Asset asset = new Asset(type.getGroupId(), type.getCompanyId(), type.getId(), code, null);
    asset.describe(
        type.getId(), code, new AssetDetails(name, serial, value, actor.since(), null, null));
    asset = assets.save(asset);
    log(actor, asset, AssetEventAction.CREATED);
    return asset;
  }

  private void place(Actor actor, Asset asset, UUID employeeId, UUID unitId, String note) {
    asset.place(AssetStatus.IN_USE, employeeId, unitId, note, actor.since());
    log(actor, assets.save(asset), AssetEventAction.ASSIGNED);
  }

  private void log(Actor actor, Asset asset, AssetEventAction action) {
    events.save(
        new AssetEvent(
            asset,
            action,
            null,
            actor.since(),
            actor.accountId(),
            actor.email(),
            null,
            Instant.now(clock)));
  }

  /** The demo HR account the seeded events are logged under. */
  private record Actor(UUID accountId, String email, LocalDate since) {}
}
