package vn.hrmpig.organization.internal.service.devseed;

import java.util.List;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import vn.hrmpig.organization.internal.dto.CompanyRequest;
import vn.hrmpig.organization.internal.dto.UnitRequest;
import vn.hrmpig.organization.internal.entity.UnitType;
import vn.hrmpig.organization.internal.service.CompanyService;
import vn.hrmpig.organization.internal.service.UnitService;
import vn.hrmpig.shared.devseed.DevSeedContext;
import vn.hrmpig.shared.devseed.DevSeedStep;

/**
 * Demo companies and unit trees (TASK-050): two companies, four units each (three levels in PIG,
 * two in FEED). Creating a company also creates its four template roles (TASK-015 AC9).
 */
@Component
@ConditionalOnProperty(name = "app.seed.demo", havingValue = "true")
class OrganizationDevSeed implements DevSeedStep {

  private static final List<DemoCompany> COMPANIES =
      List.of(
          new DemoCompany(
              "PIG",
              "Công ty Chăn nuôi PIG",
              "PIG",
              List.of(
                  new DemoUnit("CN-HN", "Chi nhánh Hà Nội", UnitType.BRANCH, null),
                  new DemoUnit("HN-KD", "Phòng Kinh doanh", UnitType.DEPARTMENT, "CN-HN"),
                  new DemoUnit("HN-KD-MB", "Tổ Kinh doanh Miền Bắc", UnitType.DEPARTMENT, "HN-KD"),
                  new DemoUnit("HN-KT", "Phòng Kế toán", UnitType.DEPARTMENT, "CN-HN"))),
          new DemoCompany(
              "FEED",
              "Công ty Thức ăn chăn nuôi FEED",
              "FED",
              List.of(
                  new DemoUnit("NM-BN", "Nhà máy Bắc Ninh", UnitType.BRANCH, null),
                  new DemoUnit("BN-SX", "Phòng Sản xuất", UnitType.DEPARTMENT, "NM-BN"),
                  new DemoUnit("VP", "Văn phòng công ty", UnitType.DEPARTMENT, null),
                  new DemoUnit("VP-NS", "Phòng Nhân sự", UnitType.DEPARTMENT, "VP"))));

  private final CompanyService companies;
  private final UnitService units;

  OrganizationDevSeed(CompanyService companies, UnitService units) {
    this.companies = companies;
    this.units = units;
  }

  @Override
  public int order() {
    return 10;
  }

  @Override
  public void seed(DevSeedContext context) {
    for (DemoCompany company : COMPANIES) {
      UUID companyId =
          companies
              .create(
                  new CompanyRequest(
                      company.code(), company.name(), company.prefix(), null, null, null))
              .id();
      context.putCompany(company.code(), companyId);
      for (DemoUnit unit : company.units()) {
        UUID parentId = unit.parent() == null ? null : context.unit(company.code(), unit.parent());
        UUID unitId =
            units
                .create(
                    companyId,
                    new UnitRequest(unit.code(), unit.name(), unit.type(), parentId, null))
                .id();
        context.putUnit(company.code(), unit.code(), unitId);
      }
    }
  }

  private record DemoCompany(String code, String name, String prefix, List<DemoUnit> units) {}

  private record DemoUnit(String code, String name, UnitType type, String parent) {}
}
