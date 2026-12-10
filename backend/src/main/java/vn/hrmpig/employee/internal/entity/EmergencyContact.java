package vn.hrmpig.employee.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.util.Objects;

/** Who to call in an emergency; all three parts are optional. */
@Embeddable
public class EmergencyContact {

  @Column(name = "emergency_name")
  private String name;

  @Column(name = "emergency_relation")
  private String relation;

  @Column(name = "emergency_phone")
  private String phone;

  /** For JPA only. */
  protected EmergencyContact() {}

  /**
   * Creates the contact.
   *
   * @param name full name
   * @param relation relation to the employee
   * @param phone phone
   */
  public EmergencyContact(String name, String relation, String phone) {
    this.name = name;
    this.relation = relation;
    this.phone = phone;
  }

  public String getName() {
    return name;
  }

  public String getRelation() {
    return relation;
  }

  public String getPhone() {
    return phone;
  }

  /** True when no part is filled. */
  public boolean isEmpty() {
    return name == null && relation == null && phone == null;
  }

  @Override
  public boolean equals(Object other) {
    return other instanceof EmergencyContact c
        && Objects.equals(name, c.name)
        && Objects.equals(relation, c.relation)
        && Objects.equals(phone, c.phone);
  }

  @Override
  public int hashCode() {
    return Objects.hash(name, relation, phone);
  }
}
