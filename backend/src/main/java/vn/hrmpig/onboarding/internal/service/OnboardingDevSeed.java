package vn.hrmpig.onboarding.internal.service;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;
import vn.hrmpig.identity.IdentityFacade;
import vn.hrmpig.onboarding.ChecklistKind;
import vn.hrmpig.onboarding.internal.dto.TemplateItemRequest;
import vn.hrmpig.onboarding.internal.dto.TemplateRequest;
import vn.hrmpig.onboarding.internal.entity.AssigneeKind;
import vn.hrmpig.shared.devseed.DevSeedContext;
import vn.hrmpig.shared.devseed.DevSeedOnly;
import vn.hrmpig.shared.devseed.DevSeedStep;

/**
 * Demo onboarding &amp; offboarding checklist templates per company (TASK-072). Runs after employee
 * and asset seeds so existing demo records remain untouched while new hires/leavers get templates.
 */
@Component
@DevSeedOnly
class OnboardingDevSeed implements DevSeedStep {

  private final OnboardingTemplateService templateService;
  private final IdentityFacade identity;

  OnboardingDevSeed(OnboardingTemplateService templateService, IdentityFacade identity) {
    this.templateService = templateService;
    this.identity = identity;
  }

  @Override
  public int order() {
    return 60;
  }

  @Override
  public void seed(DevSeedContext context) {
    for (String company : context.companyCodes()) {
      UUID companyId = context.company(company);
      Optional<UUID> hrRole = identity.companyHrRoleId(companyId);
      if (hrRole.isEmpty()) {
        continue;
      }
      UUID hrRoleId = hrRole.get();
      templateService.create(
          companyId,
          new TemplateRequest(
              ChecklistKind.ONBOARDING,
              "Tiếp nhận nhân viên mới",
              "Mẫu tiếp nhận mặc định theo công ty",
              true,
              true,
              null,
              List.of(
                  new TemplateItemRequest(
                      null,
                      "Ký hợp đồng và hoàn thiện hồ sơ",
                      "Thu thập bản sao CCCD và hồ sơ cá nhân",
                      AssigneeKind.ROLE,
                      hrRoleId,
                      null,
                      0),
                  new TemplateItemRequest(
                      null,
                      "Cấp thiết bị làm việc và tài khoản",
                      null,
                      AssigneeKind.ROLE,
                      hrRoleId,
                      null,
                      0)),
              null));

      templateService.create(
          companyId,
          new TemplateRequest(
              ChecklistKind.OFFBOARDING,
              "Nghỉ việc và bàn giao",
              "Mẫu nghỉ việc mặc định theo công ty",
              true,
              true,
              hrRoleId,
              List.of(
                  new TemplateItemRequest(
                      null,
                      "Bàn giao công việc và tài liệu",
                      null,
                      AssigneeKind.ROLE,
                      hrRoleId,
                      null,
                      -1),
                  new TemplateItemRequest(
                      null,
                      "Khoá tài khoản và thu hồi thẻ ra vào",
                      null,
                      AssigneeKind.ROLE,
                      hrRoleId,
                      null,
                      0)),
              null));
    }
  }
}
