package vn.hrmpig.workflow.internal.entity;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import vn.hrmpig.shared.tenant.CompanyScopedEntity;

/** A kind of request of one company, with its fields and approval route (BR-09, BR-10). */
@Entity
@Table(name = "wf_request_type")
public class RequestType extends CompanyScopedEntity {

  @Enumerated(EnumType.STRING)
  @Column(name = "template_code", updatable = false)
  private RequestTypeTemplate templateCode;

  @Column(name = "name", nullable = false)
  private String name;

  @Column(name = "description")
  private String description;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false)
  private RequestTypeStatus status;

  /** Requests a month per employee before new ones are tagged (TASK-036 AC16); null = none. */
  @Column(name = "monthly_quota")
  private Integer monthlyQuota;

  @ElementCollection
  @CollectionTable(name = "wf_request_field", joinColumns = @JoinColumn(name = "request_type_id"))
  @OrderColumn(name = "position")
  private List<RequestField> fields = new ArrayList<>();

  @ElementCollection
  @CollectionTable(name = "wf_route_step", joinColumns = @JoinColumn(name = "request_type_id"))
  @OrderColumn(name = "position")
  private List<RouteStep> steps = new ArrayList<>();

  /** For JPA only. */
  protected RequestType() {}

  /**
   * Creates a type; HR types start inactive, templates active.
   *
   * @param groupId group
   * @param companyId company
   * @param templateCode the BR-09 template, or {@code null}
   * @param status initial state
   */
  public RequestType(
      UUID groupId, UUID companyId, RequestTypeTemplate templateCode, RequestTypeStatus status) {
    super(groupId, companyId);
    this.templateCode = templateCode;
    this.status = status;
  }

  /** Replaces name, description, fields and route. */
  public void define(
      String name, String description, List<RequestField> fields, List<RouteStep> steps) {
    this.name = name;
    this.description = description;
    this.fields.clear();
    this.fields.addAll(fields);
    this.steps.clear();
    this.steps.addAll(steps);
  }

  /** Sets the monthly quota; {@code null} = none. */
  public void setMonthlyQuota(Integer monthlyQuota) {
    this.monthlyQuota = monthlyQuota;
  }

  public Integer getMonthlyQuota() {
    return monthlyQuota;
  }

  /** Employees may (or may no longer) send requests of this type. */
  public void setStatus(RequestTypeStatus status) {
    this.status = status;
  }

  public RequestTypeTemplate getTemplateCode() {
    return templateCode;
  }

  public String getName() {
    return name;
  }

  public String getDescription() {
    return description;
  }

  public RequestTypeStatus getStatus() {
    return status;
  }

  public List<RequestField> getFields() {
    return List.copyOf(fields);
  }

  public List<RouteStep> getSteps() {
    return List.copyOf(steps);
  }
}
