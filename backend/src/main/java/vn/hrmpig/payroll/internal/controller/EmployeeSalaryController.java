package vn.hrmpig.payroll.internal.controller;

import jakarta.validation.Valid;
import java.net.URI;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.hrmpig.payroll.internal.dto.EmployeeSalaryOverviewResponse;
import vn.hrmpig.payroll.internal.dto.EmployeeSalaryRequest;
import vn.hrmpig.payroll.internal.dto.EmployeeSalaryResponse;
import vn.hrmpig.payroll.internal.service.EmployeeSalaryService;

/** REST endpoints for effective-dated employee salary profiles (US-33, BR-03). */
@RestController
@RequestMapping("/api/v1")
class EmployeeSalaryController {

  private final EmployeeSalaryService service;

  EmployeeSalaryController(EmployeeSalaryService service) {
    this.service = service;
  }

  @GetMapping("/companies/{companyId}/employees/{employeeId}/salaries")
  EmployeeSalaryOverviewResponse list(
      @PathVariable UUID companyId,
      @PathVariable UUID employeeId,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
          LocalDate asOf) {
    return service.list(companyId, employeeId, asOf);
  }

  @PostMapping("/companies/{companyId}/employees/{employeeId}/salaries")
  ResponseEntity<EmployeeSalaryResponse> create(
      @PathVariable UUID companyId,
      @PathVariable UUID employeeId,
      @Valid @RequestBody EmployeeSalaryRequest request) {
    EmployeeSalaryResponse created = service.create(companyId, employeeId, request);
    URI location =
        URI.create(
            "/api/v1/companies/"
                + companyId
                + "/employees/"
                + employeeId
                + "/salaries/"
                + created.id());
    return ResponseEntity.created(location).body(created);
  }

  @PutMapping("/companies/{companyId}/employees/{employeeId}/salaries/{salaryId}")
  EmployeeSalaryResponse update(
      @PathVariable UUID companyId,
      @PathVariable UUID employeeId,
      @PathVariable UUID salaryId,
      @Valid @RequestBody EmployeeSalaryRequest request) {
    return service.update(companyId, employeeId, salaryId, request);
  }

  @DeleteMapping("/companies/{companyId}/employees/{employeeId}/salaries/{salaryId}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void delete(
      @PathVariable UUID companyId, @PathVariable UUID employeeId, @PathVariable UUID salaryId) {
    service.delete(companyId, employeeId, salaryId);
  }
}
