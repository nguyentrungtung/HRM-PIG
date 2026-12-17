package vn.hrmpig.correspondence.internal.service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.stereotype.Component;
import vn.hrmpig.correspondence.LetterDirection;
import vn.hrmpig.correspondence.internal.entity.CorrespondenceAssignment;
import vn.hrmpig.correspondence.internal.entity.CorrespondenceLetter;
import vn.hrmpig.correspondence.internal.entity.CorrespondenceRegister;
import vn.hrmpig.correspondence.internal.repository.CorrespondenceAssignmentRepository;
import vn.hrmpig.correspondence.internal.repository.CorrespondenceLetterRepository;
import vn.hrmpig.correspondence.internal.repository.CorrespondenceRegisterRepository;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.employee.EmployeeProfile;
import vn.hrmpig.identity.IdentityFacade;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.devseed.DevSeedContext;
import vn.hrmpig.shared.devseed.DevSeedOnly;
import vn.hrmpig.shared.devseed.DevSeedStep;

/** Demo correspondence registers and sample incoming/outgoing letters per demo company. */
@Component
@DevSeedOnly
class CorrespondenceDevSeed implements DevSeedStep {

  private final CorrespondenceRegisterRepository registers;
  private final CorrespondenceLetterRepository letters;
  private final CorrespondenceAssignmentRepository assignments;
  private final EmployeeFacade employees;
  private final IdentityFacade identity;
  private final OrganizationFacade orgs;
  private final Clock clock;

  @SuppressWarnings("PMD.ExcessiveParameterList")
  CorrespondenceDevSeed(
      CorrespondenceRegisterRepository registers,
      CorrespondenceLetterRepository letters,
      CorrespondenceAssignmentRepository assignments,
      EmployeeFacade employees,
      IdentityFacade identity,
      OrganizationFacade orgs,
      Clock clock) {
    this.registers = registers;
    this.letters = letters;
    this.assignments = assignments;
    this.employees = employees;
    this.identity = identity;
    this.orgs = orgs;
    this.clock = clock;
  }

  @Override
  public int order() {
    return 70;
  }

  @Override
  public void seed(DevSeedContext context) {
    UUID groupId = orgs.groupId();
    LocalDate today = clock.instant().atZone(CorrespondenceRules.VN_ZONE).toLocalDate();
    int year = today.getYear();
    for (String company : context.companyCodes()) {
      UUID companyId = context.company(company);
      UUID staffEmpId = context.accountHolder(company, DevSeedContext.STAFF_PREFIX);
      EmployeeProfile staff = employees.profile(staffEmpId).orElse(null);
      UUID managerEmpId = context.accountHolder(company, DevSeedContext.MANAGER_PREFIX);
      EmployeeProfile manager = employees.profile(managerEmpId).orElse(null);
      UUID hrAccountId =
          identity.accountIdByEmail(DevSeedContext.accountEmail("hr", company)).orElse(null);
      if (staff == null || staff.accountId() == null || manager == null || hrAccountId == null) {
        continue;
      }
      seedCompany(new SeedCompany(groupId, companyId, year, today, staff, manager, hrAccountId));
    }
  }

  private void seedCompany(SeedCompany company) {
    CorrespondenceRegister incomingReg =
        registers.save(
            new CorrespondenceRegister(
                company.groupId(),
                company.companyId(),
                new CorrespondenceRegister.RegisterSpec(
                    LetterDirection.INCOMING,
                    "Sổ công văn đến " + company.year(),
                    "CVD",
                    company.year(),
                    true)));
    CorrespondenceRegister outgoingReg =
        registers.save(
            new CorrespondenceRegister(
                company.groupId(),
                company.companyId(),
                new CorrespondenceRegister.RegisterSpec(
                    LetterDirection.OUTGOING,
                    "Sổ công văn đi " + company.year(),
                    "CVĐ",
                    company.year(),
                    true)));

    seedIncoming(company, incomingReg);
    seedOutgoing(company, outgoingReg);
  }

  private void seedIncoming(SeedCompany company, CorrespondenceRegister reg) {
    int num1 = reg.nextNumber();
    letters.save(
        CorrespondenceLetter.incoming(
            company.groupId(),
            company.companyId(),
            reg.getId(),
            new CorrespondenceLetter.IncomingSpec(
                "102/CV-UBND",
                company.today().minusDays(2),
                company.today().minusDays(1),
                "UBND Thành phố",
                "Triển khai quy định an toàn lao động năm " + company.year(),
                "Đề nghị các phòng ban rà soát và báo cáo định kỳ.",
                null,
                null),
            new CorrespondenceLetter.NumberInfo(
                company.year(),
                num1,
                CorrespondenceRules.formatNumber(num1, company.year(), reg.getCode()))));

    int num2 = reg.nextNumber();
    CorrespondenceLetter assignedLetter =
        CorrespondenceLetter.incoming(
            company.groupId(),
            company.companyId(),
            reg.getId(),
            new CorrespondenceLetter.IncomingSpec(
                "45/BHXH-BT",
                company.today().minusDays(5),
                company.today().minusDays(4),
                "BHXH Quận Cầu Giấy",
                "Đối chiếu hồ sơ BHXH quý hiện tại",
                "Phòng Nhân sự phối hợp hoàn thành trước hạn.",
                null,
                null),
            new CorrespondenceLetter.NumberInfo(
                company.year(),
                num2,
                CorrespondenceRules.formatNumber(num2, company.year(), reg.getCode())));
    assignedLetter.markInProgress();
    CorrespondenceLetter saved = letters.save(assignedLetter);
    assignments.save(
        new CorrespondenceAssignment(
            company.groupId(),
            company.companyId(),
            new CorrespondenceAssignment.AssignmentActors(
                company.manager().accountId(),
                company.manager().fullName(),
                company.staff().id(),
                company.staff().accountId(),
                company.staff().unitId(),
                company.staff().fullName()),
            new CorrespondenceAssignment.AssignmentSpec(
                saved.getId(),
                1,
                "Tổng hợp danh sách nhân sự tăng mới gửi lại văn thư",
                company.today().plusDays(3))));
    registers.save(reg);
  }

  private void seedOutgoing(SeedCompany company, CorrespondenceRegister reg) {
    letters.save(
        CorrespondenceLetter.outgoingDraft(
            company.groupId(),
            company.companyId(),
            reg.getId(),
            company.year(),
            new CorrespondenceLetter.OutgoingDraftSpec(
                "Công văn đề nghị xác nhận tham gia hội thảo",
                "Kính gửi Ban tổ chức về việc cử nhân sự tham gia.",
                "Hiệp hội Doanh nghiệp",
                null,
                null),
            new CorrespondenceLetter.AuthorInfo(
                company.staff().id(),
                company.staff().accountId(),
                company.staff().unitId(),
                company.staff().fullName())));

    EmployeeProfile hrProfile =
        employees.profileByAccount(company.hrAccountId()).orElse(company.staff());
    int num = reg.nextNumber();
    CorrespondenceLetter numbered =
        CorrespondenceLetter.outgoingDraft(
            company.groupId(),
            company.companyId(),
            reg.getId(),
            company.year(),
            new CorrespondenceLetter.OutgoingDraftSpec(
                "Thông báo lịch nghỉ lễ theo quy định",
                "Thông báo tới đối tác và đơn vị liên quan.",
                "Các đơn vị đối tác",
                null,
                null),
            new CorrespondenceLetter.AuthorInfo(
                hrProfile.id(), company.hrAccountId(), hrProfile.unitId(), hrProfile.fullName()));
    numbered.assignNumber(
        num, CorrespondenceRules.formatNumber(num, company.year(), reg.getCode()), clock.instant());
    letters.save(numbered);
    registers.save(reg);
  }

  private record SeedCompany(
      UUID groupId,
      UUID companyId,
      int year,
      LocalDate today,
      EmployeeProfile staff,
      EmployeeProfile manager,
      UUID hrAccountId) {}
}
