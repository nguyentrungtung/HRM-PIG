package vn.hrmpig.employee.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Embeddable;
import java.time.LocalDate;
import java.util.Objects;
import vn.hrmpig.shared.crypto.EncryptedStringConverter;

/** A dependent for personal income tax; the tax code is encrypted (BR-03). */
@Embeddable
public class Dependent {

  @Column(name = "full_name", nullable = false)
  private String fullName;

  @Column(name = "relation", nullable = false)
  private String relation;

  @Column(name = "date_of_birth")
  private LocalDate dateOfBirth;

  @Convert(converter = EncryptedStringConverter.class)
  @Column(name = "tax_code")
  private String taxCode;

  /** For JPA only. */
  protected Dependent() {}

  /**
   * Creates the dependent.
   *
   * @param fullName full name
   * @param relation relation to the employee
   * @param dateOfBirth date of birth
   * @param taxCode tax code, or null
   */
  public Dependent(String fullName, String relation, LocalDate dateOfBirth, String taxCode) {
    this.fullName = fullName;
    this.relation = relation;
    this.dateOfBirth = dateOfBirth;
    this.taxCode = taxCode;
  }

  public String getFullName() {
    return fullName;
  }

  public String getRelation() {
    return relation;
  }

  public LocalDate getDateOfBirth() {
    return dateOfBirth;
  }

  public String getTaxCode() {
    return taxCode;
  }

  /** Same person, ignoring the tax code. */
  boolean samePerson(Dependent other) {
    return Objects.equals(fullName, other.fullName)
        && Objects.equals(relation, other.relation)
        && Objects.equals(dateOfBirth, other.dateOfBirth);
  }

  @Override
  public boolean equals(Object other) {
    return other instanceof Dependent d && samePerson(d) && Objects.equals(taxCode, d.taxCode);
  }

  @Override
  public int hashCode() {
    return Objects.hash(fullName, relation, dateOfBirth, taxCode);
  }
}
