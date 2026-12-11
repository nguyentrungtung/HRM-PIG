package vn.hrmpig.organization.internal.service.devseed;

import jakarta.validation.Validator;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;
import vn.hrmpig.organization.internal.dto.CompanyRequest;
import vn.hrmpig.organization.internal.dto.UnitRequest;
import vn.hrmpig.organization.internal.entity.UnitType;
import vn.hrmpig.organization.internal.service.CompanyService;
import vn.hrmpig.organization.internal.service.UnitService;
import vn.hrmpig.shared.devseed.DevSeedContext;
import vn.hrmpig.shared.devseed.DevSeedOnly;
import vn.hrmpig.shared.devseed.DevSeedStep;
import vn.hrmpig.shared.devseed.DevSeedValidation;

/**
 * Demo companies and unit trees (TASK-050): two companies, four units each (three levels in PIG,
 * two in FEED), and the unit each company's demo manager leads. Creating a company also creates its
 * four template roles (TASK-015 AC9).
 */
@Component
@DevSeedOnly
class OrganizationDevSeed implements DevSeedStep {

  private static final List<DemoCompany> COMPANIES =
      List.of(
          new DemoCompany(
              "PIG",
              "Công ty Chăn nuôi PIG",
              "PIG",
              "HN-KD",
              List.of(
                  new DemoUnit("CN-HN", "Chi nhánh Hà Nội", UnitType.BRANCH, null),
                  new DemoUnit("HN-KD", "Phòng Kinh doanh", UnitType.DEPARTMENT, "CN-HN"),
                  new DemoUnit("HN-KD-MB", "Tổ Kinh doanh Miền Bắc", UnitType.DEPARTMENT, "HN-KD"),
                  new DemoUnit("HN-KT", "Phòng Kế toán", UnitType.DEPARTMENT, "CN-HN"))),
          new DemoCompany(
              "FEED",
              "Công ty Thức ăn chăn nuôi FEED",
              "FED",
              "BN-SX",
              List.of(
                  new DemoUnit("NM-BN", "Nhà máy Bắc Ninh", UnitType.BRANCH, null),
                  new DemoUnit("BN-SX", "Phòng Sản xuất", UnitType.DEPARTMENT, "NM-BN"),
                  new DemoUnit("VP", "Văn phòng công ty", UnitType.DEPARTMENT, null),
                  new DemoUnit("VP-NS", "Phòng Nhân sự", UnitType.DEPARTMENT, "VP"))));

  private final CompanyService companies;
  private final UnitService units;
  private final Validator validator;

  OrganizationDevSeed(CompanyService companies, UnitService units, Validator validator) {
    this.companies = companies;
    this.units = units;
    this.validator = validator;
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
                  DevSeedValidation.valid(
                      validator,
                      new CompanyRequest(
                          company.code(), company.name(), company.prefix(), null, null, null)))
              .id();
      context.putCompany(company.code(), companyId);
      for (DemoUnit unit : company.units()) {
        UUID parentId = unit.parent() == null ? null : context.unit(company.code(), unit.parent());
        UUID unitId =
            units
                .create(
                    companyId,
                    DevSeedValidation.valid(
                        validator,
                        new UnitRequest(
                            unit.code(), unit.name(), unit.type(), parentId, null, null)))
                .id();
        context.putUnit(company.code(), unit.code(), unitId);
      }
      context.putManagedUnit(company.code(), company.managedUnit());
    }
  }

  private record DemoCompany(
      String code, String name, String prefix, String managedUnit, List<DemoUnit> units) {}

  private record DemoUnit(String code, String name, UnitType type, String parent) {}
}
