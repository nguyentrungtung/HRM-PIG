package vn.hrmpig.payroll.internal.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.payroll.internal.dto.FamilyDeductionPayload;
import vn.hrmpig.payroll.internal.dto.FormulaItemKind;
import vn.hrmpig.payroll.internal.dto.InsurancePayload;
import vn.hrmpig.payroll.internal.dto.InsurancePayload.InsuranceItemPayload;
import vn.hrmpig.payroll.internal.dto.PitPayload;
import vn.hrmpig.payroll.internal.dto.PitPayload.PitBracketPayload;
import vn.hrmpig.payroll.internal.dto.TaxTableType;
import vn.hrmpig.payroll.internal.entity.OvertimeRate;
import vn.hrmpig.payroll.internal.entity.SalaryValues;
import vn.hrmpig.payroll.internal.repository.OvertimeRateRepository;
import vn.hrmpig.payroll.internal.service.formula.FormulaItemSpec;
import vn.hrmpig.shared.devseed.DevSeedContext;
import vn.hrmpig.shared.devseed.DevSeedOnly;
import vn.hrmpig.shared.devseed.DevSeedStep;

/**
 * Seeds a baseline formula set, statutory tax/insurance tables, and default overtime multipliers
 * for demo companies in dev (TASK-074).
 */
@Component
@DevSeedOnly
class PayrollDevSeed implements DevSeedStep {

  private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

  private final FormulaSetService formulaSets;
  private final TaxTableService taxTables;
  private final OvertimeRateRepository overtimeRates;
  private final EmployeeSalaryService employeeSalaries;
  private final BankExportTemplateService bankTemplates;
  private final OrganizationFacade organization;
  private final Clock clock;

  @SuppressWarnings("PMD.ExcessiveParameterList")
  PayrollDevSeed(
      FormulaSetService formulaSets,
      TaxTableService taxTables,
      OvertimeRateRepository overtimeRates,
      EmployeeSalaryService employeeSalaries,
      BankExportTemplateService bankTemplates,
      OrganizationFacade organization,
      Clock clock) {
    this.formulaSets = formulaSets;
    this.taxTables = taxTables;
    this.overtimeRates = overtimeRates;
    this.employeeSalaries = employeeSalaries;
    this.bankTemplates = bankTemplates;
    this.organization = organization;
    this.clock = clock;
  }

  @Override
  public int order() {
    return 60;
  }

  @Override
  public void seed(DevSeedContext context) {
    UUID groupId = organization.groupId();
    LocalDate effectiveStart = LocalDate.of(LocalDate.now(clock.withZone(VN_ZONE)).getYear(), 1, 1);
    for (String company : context.companyCodes()) {
      UUID companyId = context.company(company);
      seedCompany(groupId, companyId, effectiveStart);
      seedSampleSalaries(context, groupId, company, companyId, effectiveStart);
    }
  }

  private void seedSampleSalaries(
      DevSeedContext context,
      UUID groupId,
      String companyCode,
      UUID companyId,
      LocalDate effectiveStart) {
    UUID managerId = context.accountHolder(companyCode, DevSeedContext.MANAGER_PREFIX);
    employeeSalaries.seedMilestone(
        groupId,
        companyId,
        managerId,
        new SalaryValues(
            effectiveStart,
            22_000_000L,
            18_000_000L,
            2_000_000L,
            730_000L,
            "Phụ cấp trách nhiệm 2.000.000, ăn trưa 730.000",
            1,
            "1903000112233",
            "Techcombank",
            "Chi nhánh Hà Nội",
            "Lương đầu năm mẫu"));
    UUID staffId = context.accountHolder(companyCode, DevSeedContext.STAFF_PREFIX);
    employeeSalaries.seedMilestone(
        groupId,
        companyId,
        staffId,
        new SalaryValues(
            effectiveStart,
            12_000_000L,
            10_000_000L,
            1_000_000L,
            730_000L,
            "Phụ cấp đi lại 1.000.000, ăn trưa 730.000",
            0,
            "0011002233445",
            "Vietcombank",
            "Chi nhánh Sở giao dịch",
            "Mức lương khởi điểm"));
  }

  private void seedCompany(UUID groupId, UUID companyId, LocalDate effectiveStart) {
    formulaSets.seedVersion(groupId, companyId, "Bảng công thức chuẩn", "Hệ thống", defaultItems());
    taxTables.seedRow(
        groupId,
        companyId,
        TaxTableType.INSURANCE,
        effectiveStart,
        "Tỷ lệ bảo hiểm người lao động",
        defaultInsurance());
    taxTables.seedRow(
        groupId,
        companyId,
        TaxTableType.PIT_BRACKET,
        effectiveStart,
        "Biểu thuế TNCN luỹ tiến 7 bậc",
        defaultPit());
    taxTables.seedRow(
        groupId,
        companyId,
        TaxTableType.FAMILY_DEDUCTION,
        effectiveStart,
        "Mức giảm trừ gia cảnh",
        new FamilyDeductionPayload(new BigDecimal("11000000"), new BigDecimal("4400000")));
    overtimeRates.saveAndFlush(new OvertimeRate(groupId, companyId));
    bankTemplates.seedDefaults(groupId, companyId);
  }

  private static List<FormulaItemSpec> defaultItems() {
    return List.of(
        new FormulaItemSpec(
            "luong_theo_cong",
            "Lương theo công",
            FormulaItemKind.TAXABLE_INCOME,
            1,
            "if(cong_chuan > 0, luong_co_ban / cong_chuan * cong_huong_luong, 0)"),
        new FormulaItemSpec(
            "luong_lam_them",
            "Lương làm thêm giờ",
            FormulaItemKind.TAXABLE_INCOME,
            2,
            "if(cong_chuan > 0, luong_co_ban / cong_chuan / 8 * (gio_lam_them_ngay_thuong *"
                + " he_so_ot_ngay_thuong + gio_lam_them_ngay_nghi * he_so_ot_ngay_nghi +"
                + " gio_lam_them_ngay_le * he_so_ot_ngay_le), 0)"),
        new FormulaItemSpec(
            "tong_thu_nhap",
            "Tổng thu nhập",
            FormulaItemKind.TAXABLE_INCOME,
            3,
            "luong_theo_cong + luong_lam_them + phu_cap + phu_cap_khong_chiu_thue + thuong"),
        new FormulaItemSpec(
            "bhxh_nld",
            "BHXH (NLĐ)",
            FormulaItemKind.DEDUCTION,
            4,
            "min(luong_dong_bh, tran_bhxh_bhyt) * ty_le_bhxh_nld"),
        new FormulaItemSpec(
            "bhyt_nld",
            "BHYT (NLĐ)",
            FormulaItemKind.DEDUCTION,
            5,
            "min(luong_dong_bh, tran_bhyt) * ty_le_bhyt_nld"),
        new FormulaItemSpec(
            "bhtn_nld",
            "BHTN (NLĐ)",
            FormulaItemKind.DEDUCTION,
            6,
            "min(luong_dong_bh, tran_bhtn) * ty_le_bhtn_nld"),
        new FormulaItemSpec(
            "giam_tru_gia_canh",
            "Giảm trừ gia cảnh",
            FormulaItemKind.NON_TAXABLE_INCOME,
            7,
            "giam_tru_ban_than + so_nguoi_phu_thuoc * giam_tru_phu_thuoc"),
        new FormulaItemSpec(
            "thu_nhap_tinh_thue",
            "Thu nhập tính thuế",
            FormulaItemKind.TAXABLE_INCOME,
            8,
            "max(0, tong_thu_nhap - phu_cap_khong_chiu_thue - bhxh_nld - bhyt_nld - bhtn_nld -"
                + " giam_tru_gia_canh)"),
        new FormulaItemSpec(
            "thue_tncn", "Thuế TNCN", FormulaItemKind.DEDUCTION, 9, "pit(thu_nhap_tinh_thue)"),
        new FormulaItemSpec(
            "thuc_linh",
            "Thực lĩnh",
            FormulaItemKind.TAXABLE_INCOME,
            10,
            "tong_thu_nhap - bhxh_nld - bhyt_nld - bhtn_nld - thue_tncn - khau_tru_khac"));
  }

  private static InsurancePayload defaultInsurance() {
    return new InsurancePayload(
        List.of(
            new InsuranceItemPayload("BHXH", new BigDecimal("8"), new BigDecimal("46800000")),
            new InsuranceItemPayload("BHYT", new BigDecimal("1.5"), new BigDecimal("46800000")),
            new InsuranceItemPayload("BHTN", new BigDecimal("1"), new BigDecimal("99200000"))));
  }

  private static PitPayload defaultPit() {
    return new PitPayload(
        List.of(
            new PitBracketPayload(
                1, BigDecimal.ZERO, new BigDecimal("5000000"), new BigDecimal("5")),
            new PitBracketPayload(
                2, new BigDecimal("5000000"), new BigDecimal("10000000"), new BigDecimal("10")),
            new PitBracketPayload(
                3, new BigDecimal("10000000"), new BigDecimal("18000000"), new BigDecimal("15")),
            new PitBracketPayload(
                4, new BigDecimal("18000000"), new BigDecimal("32000000"), new BigDecimal("20")),
            new PitBracketPayload(
                5, new BigDecimal("32000000"), new BigDecimal("52000000"), new BigDecimal("25")),
            new PitBracketPayload(
                6, new BigDecimal("52000000"), new BigDecimal("80000000"), new BigDecimal("30")),
            new PitBracketPayload(7, new BigDecimal("80000000"), null, new BigDecimal("35"))));
  }
}
