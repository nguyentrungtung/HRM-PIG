package vn.hrmpig.workflow.internal.controller;

import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.hrmpig.workflow.internal.dto.UpdateWorkflowSettingsRequest;
import vn.hrmpig.workflow.internal.dto.WorkflowSettingsResponse;
import vn.hrmpig.workflow.internal.service.WorkflowSettingsService;

/** Company workflow reminder settings (US-16); contract in docs/api/openapi.yaml. */
@RestController
@RequestMapping("/api/v1")
class WorkflowSettingsController {

  private final WorkflowSettingsService service;

  WorkflowSettingsController(WorkflowSettingsService service) {
    this.service = service;
  }

  @GetMapping("/companies/{companyId}/workflow-settings")
  WorkflowSettingsResponse get(@PathVariable UUID companyId) {
    return service.get(companyId);
  }

  @PutMapping("/companies/{companyId}/workflow-settings")
  WorkflowSettingsResponse update(
      @PathVariable UUID companyId, @Valid @RequestBody UpdateWorkflowSettingsRequest body) {
    return service.update(companyId, body);
  }
}
